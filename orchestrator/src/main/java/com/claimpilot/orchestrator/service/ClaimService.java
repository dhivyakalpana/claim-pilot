package com.claimpilot.orchestrator.service;

import com.claimpilot.common.ClaimMessage;
import com.claimpilot.common.Data;
import com.claimpilot.common.MessageCodec;
import com.claimpilot.common.Step;
import com.claimpilot.common.Topics;
import com.claimpilot.orchestrator.domain.*;
import com.claimpilot.orchestrator.dto.Dtos.*;
import com.claimpilot.orchestrator.repo.AuditRepository;
import com.claimpilot.orchestrator.repo.ClaimRepository;
import com.claimpilot.orchestrator.repo.ProcessedMessageRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.*;

/**
 * Saga-style orchestrator. A claim moves INTAKE -> COVERAGE -> FRAUD -> VALUATION -> DECISION. For each step it sends a
 * command to that agent over Kafka and waits for the reply event; state, results and an audit trail live in Postgres.
 * Replies are idempotent (processed_message table) and out-of-order replies are ignored.
 */
@Service
public class ClaimService {
    private static final Logger log = LoggerFactory.getLogger(ClaimService.class);
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ClaimRepository claims;
    private final AuditRepository audits;
    private final ProcessedMessageRepository processed;
    private final KafkaTemplate<String, String> kafka;
    private final MessageCodec codec;
    private final ObjectMapper mapper;
    private final ClaimEvents events;

    public ClaimService(ClaimRepository claims, AuditRepository audits, ProcessedMessageRepository processed,
                        KafkaTemplate<String, String> kafka, MessageCodec codec, ObjectMapper mapper, ClaimEvents events) {
        this.claims = claims;
        this.audits = audits;
        this.processed = processed;
        this.kafka = kafka;
        this.codec = codec;
        this.mapper = mapper;
        this.events = events;
    }

    // ---------- commands from the API ----------

    @Transactional
    public ClaimView submit(String username, SubmitClaimRequest r) {
        Claim c = new Claim(UUID.randomUUID(), username, r.policyNumber().trim(), r.policyStartDate(), r.claimedAmount(), r.description().trim());
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("claimId", c.getId().toString());
        ctx.put("policyNumber", c.getPolicyNumber());
        ctx.put("policyStartDate", r.policyStartDate() == null ? null : r.policyStartDate().toString());
        ctx.put("claimedAmount", r.claimedAmount());
        ctx.put("description", c.getDescription());
        c.setContext(write(ctx));
        claims.saveAndFlush(c);
        audit(c.getId(), username, "SUBMITTED", "Claim submitted for policy " + c.getPolicyNumber());
        advance(c, Step.INTAKE);
        return view(c, null);
    }

    @Transactional
    public ClaimView review(UUID id, String adjuster, ReviewRequest r) {
        Claim c = claims.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Claim not found"));
        if (c.getStatus() != ClaimStatus.AWAITING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Claim is not awaiting approval");
        }
        c.setStatus(r.approve() ? ClaimStatus.APPROVED : ClaimStatus.REJECTED);
        audit(id, adjuster, r.approve() ? "HUMAN_APPROVED" : "HUMAN_REJECTED", r.note());
        publishAfterCommit(c);
        return view(c, null);
    }

    @Transactional(readOnly = true)
    public List<ClaimView> list(String username, boolean staff) {
        List<Claim> rows = staff ? claims.findAllByOrderByCreatedAtDesc() : claims.findByClaimantOrderByCreatedAtDesc(username);
        return rows.stream().map(c -> view(c, null)).toList();
    }

    @Transactional(readOnly = true)
    public ClaimView get(UUID id, String username, boolean staff) {
        Claim c = claims.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Claim not found"));
        if (!staff && !c.getClaimant().equals(username)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Claim not found");
        List<AuditView> trail = audits.findByClaimIdOrderByIdAsc(id).stream()
                .map(a -> new AuditView(a.getAt(), a.getActor(), a.getAction(), a.getDetail())).toList();
        return view(c, trail);
    }

    // ---------- replies from the agents ----------

    @KafkaListener(topics = {Topics.EVT_INTAKE, Topics.EVT_COVERAGE, Topics.EVT_FRAUD, Topics.EVT_VALUATION, Topics.EVT_DECISION})
    @Transactional
    public void onReply(String payload) {
        ClaimMessage m = codec.fromJson(payload);
        Step step = Step.valueOf(m.step());
        if (processed.existsById(m.messageId())) { log.info("Duplicate reply {} ignored", m.messageId()); return; }
        processed.save(new ProcessedMessage(m.messageId()));

        Claim c = claims.findById(UUID.fromString(m.claimId())).orElse(null);
        if (c == null || !c.getStatus().name().equals(step.name())) {
            log.warn("Ignoring {} reply for claim {} (status {})", step, m.claimId(), c == null ? "unknown" : c.getStatus());
            return;
        }
        Map<String, Object> data = m.data() == null ? Map.of() : m.data();

        if (data.containsKey("error")) {
            c.setStatus(ClaimStatus.FAILED);
            audit(c.getId(), step + "-agent", step + "_FAILED", String.valueOf(data.get("error")));
            publishAfterCommit(c);
            return;
        }
        Map<String, Object> ctx = read(c.getContext());
        ctx.put(step.name().toLowerCase(), data);
        c.setContext(write(ctx));
        audit(c.getId(), step + "-agent", step + "_DONE", abbreviate(write(data), 600));

        Step next = step.next();
        if (next != null) advance(c, next); else applyDecision(c, data);
    }

    private void applyDecision(Claim c, Map<String, Object> data) {
        String decision = Data.str(data, "decision", "REFER");
        c.setDecision(decision);
        c.setExplanation(Data.str(data, "explanation", ""));
        c.setPayableAmount(BigDecimal.valueOf(Data.num(data, "payableAmount", 0)));
        c.setStatus(switch (decision) {
            case "APPROVE" -> ClaimStatus.APPROVED;
            case "REJECT" -> ClaimStatus.REJECTED;
            default -> ClaimStatus.AWAITING_APPROVAL;
        });
        audit(c.getId(), "decision-agent", "DECISION_" + decision, Data.str(data, "reasonCodes", ""));
        publishAfterCommit(c);
    }

    // ---------- helpers ----------

    private void advance(Claim c, Step step) {
        c.setStatus(ClaimStatus.valueOf(step.name()));
        audit(c.getId(), "orchestrator", "DISPATCHED", "Sent to " + step + " agent");
        String id = c.getId().toString();
        String json = codec.toJson(new ClaimMessage(id + ":" + step.name(), id, step.name(), read(c.getContext())));
        afterCommit(() -> {
            kafka.send(step.cmdTopic(), id, json);
            events.publish(view(c, null));
        });
    }

    private void publishAfterCommit(Claim c) { afterCommit(() -> events.publish(view(c, null))); }

    private void audit(UUID claimId, String actor, String action, String detail) {
        audits.save(new AuditEntry(claimId, actor, action, detail));
    }

    private static void afterCommit(Runnable r) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { r.run(); }
        });
    }

    private ClaimView view(Claim c, List<AuditView> trail) {
        return new ClaimView(c.getId(), c.getClaimant(), c.getPolicyNumber(), c.getClaimedAmount(), c.getDescription(),
                c.getStatus().name(), c.getDecision(), c.getExplanation(), c.getPayableAmount(),
                c.getCreatedAt(), c.getUpdatedAt(), read(c.getContext()), trail);
    }

    private Map<String, Object> read(String json) {
        try { return mapper.readValue(json, MAP_TYPE); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Corrupt claim context", e); }
    }

    private String write(Object o) {
        try { return mapper.writeValueAsString(o); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    private static String abbreviate(String s, int max) { return s.length() <= max ? s : s.substring(0, max) + "…"; }
}
