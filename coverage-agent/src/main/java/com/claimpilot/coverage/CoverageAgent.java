package com.claimpilot.coverage;

import com.claimpilot.common.*;
import com.claimpilot.coverage.ClauseRepository.Clause;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * RAG over policy clauses: retrieve the most relevant clauses (pgvector similarity, or Postgres full-text
 * search when embeddings are unavailable), then RULES decide coverage from the matching clause.
 */
@Component
public class CoverageAgent {
    private static final Logger log = LoggerFactory.getLogger(CoverageAgent.class);

    private final AgentReplier replier;
    private final GeminiClient gemini;
    private final ClauseRepository clauses;
    private final StringRedisTemplate redis;

    public CoverageAgent(AgentReplier replier, GeminiClient gemini, ClauseRepository clauses, StringRedisTemplate redis) {
        this.replier = replier;
        this.gemini = gemini;
        this.clauses = clauses;
        this.redis = redis;
    }

    @KafkaListener(topics = Topics.CMD_COVERAGE)
    public void onCommand(String payload) { replier.run(Step.COVERAGE, payload, this::process); }

    /** Embed any clause that has no vector yet (needs a Gemini key). */
    @EventListener(ApplicationReadyEvent.class)
    public void backfillEmbeddings() {
        if (!gemini.enabled()) { log.info("No Gemini key: clause retrieval will use full-text search."); return; }
        try {
            for (Clause c : clauses.missingEmbeddings()) {
                gemini.embed(c.text()).ifPresent(v -> clauses.saveEmbedding(c.id(), v));
            }
            log.info("Embedded clauses available: {}", clauses.embeddedCount());
        } catch (Exception e) {
            log.warn("Embedding backfill skipped: {}", e.getMessage());
        }
    }

    Map<String, Object> process(Map<String, Object> ctx) {
        Map<String, Object> intake = Data.map(ctx, "intake");
        String type = Data.str(intake, "incidentType", "OTHER");
        String query = type.replace('_', ' ') + ". " + Data.str(intake, "summary", Data.str(ctx, "description", ""));

        String method = "TEXT";
        List<Clause> hits = List.of();
        Optional<List<Double>> emb = clauses.embeddedCount() > 0 ? embedQuery(query) : Optional.empty();
        if (emb.isPresent()) { hits = clauses.searchByVector(emb.get(), 3); method = "VECTOR"; }
        if (hits.isEmpty()) { hits = clauses.searchByText(query, 3); method = "TEXT"; }

        // Rules decide: use the retrieved clause for this incident type, else look it up directly.
        Optional<Clause> match = hits.stream().filter(c -> c.incidentType().equals(type)).findFirst();
        if (match.isEmpty()) match = clauses.findByIncidentType(type);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("retrievalMethod", method);
        out.put("retrievedClauses", hits.stream().map(Clause::incidentType).collect(Collectors.toList()));
        if (match.isEmpty()) {
            out.put("status", "UNDETERMINED");
            out.put("reason", "No policy clause matches incident type " + type);
            return out;
        }
        Clause c = match.get();
        out.put("status", c.covered() ? "COVERED" : "NOT_COVERED");
        out.put("clauseId", c.id());
        out.put("clauseText", c.text());
        out.put("maxAmount", c.maxAmount());
        out.put("deductible", c.deductible());
        return out;
    }

    private Optional<List<Double>> embedQuery(String text) {
        String key = "claimpilot:emb:" + sha256(text);
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                return Optional.of(Arrays.stream(cached.split(",")).map(Double::valueOf).collect(Collectors.toList()));
            }
        } catch (Exception e) { log.debug("Redis read skipped: {}", e.getMessage()); }
        Optional<List<Double>> e = gemini.embed(text);
        e.ifPresent(v -> {
            try {
                redis.opsForValue().set(key, v.stream().map(String::valueOf).collect(Collectors.joining(",")), Duration.ofDays(1));
            } catch (Exception ex) {
                log.debug("Redis write skipped: {}", ex.getMessage()); }
        });
        return e;
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
