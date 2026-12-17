package com.claimpilot.decision;

import com.claimpilot.common.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Business rules make the decision (APPROVE / REJECT / REFER). Gemini only writes the explanation,
 * and is told it cannot change the outcome; a template is used if Gemini is unavailable.
 */
@Component
public class DecisionAgent {
    private final AgentReplier replier;
    private final GeminiClient gemini;
    private final double autoApproveLimit;
    private final double fraudReferScore;

    public DecisionAgent(AgentReplier replier, GeminiClient gemini,
                         @Value("${decision.auto-approve-limit}") double autoApproveLimit,
                         @Value("${decision.fraud-refer-score}") double fraudReferScore) {
        this.replier = replier;
        this.gemini = gemini;
        this.autoApproveLimit = autoApproveLimit;
        this.fraudReferScore = fraudReferScore;
    }

    @KafkaListener(topics = Topics.CMD_DECISION)
    public void onCommand(String payload) { replier.run(Step.DECISION, payload, this::process); }

    Map<String, Object> process(Map<String, Object> ctx) {
        String coverage = Data.str(Data.map(ctx, "coverage"), "status", "UNDETERMINED");
        double fraud = Data.num(Data.map(ctx, "fraud"), "score", 0);
        double payable = Data.num(Data.map(ctx, "valuation"), "payableAmount", 0);

        String decision;
        List<String> reasons = new ArrayList<>();
        if ("NOT_COVERED".equals(coverage)) {
            decision = "REJECT"; reasons.add("INCIDENT_NOT_COVERED");
        } else if ("UNDETERMINED".equals(coverage)) {
            decision = "REFER"; reasons.add("COVERAGE_UNDETERMINED");
        } else if (fraud >= fraudReferScore) {
            decision = "REFER"; reasons.add("HIGH_FRAUD_SCORE");
        } else if (payable <= 0) {
            decision = "REJECT"; reasons.add("NOTHING_PAYABLE_AFTER_DEDUCTIBLE");
        } else if (payable > autoApproveLimit) {
            decision = "REFER"; reasons.add("ABOVE_AUTO_APPROVAL_LIMIT");
        } else {
            decision = "APPROVE"; reasons.add("COVERED_LOW_RISK_WITHIN_LIMIT");
        }

        String explanation = null;
        String source = "TEMPLATE";
        Optional<String> ai = gemini.generate("""
                Write a clear, polite 2-3 sentence explanation of an insurance claim outcome for the claimant.
                The decision is FINAL and you must not change or question it. Do not invent facts.
                Decision: %s
                Reason codes: %s
                Coverage status: %s (clause: %s)
                Payable amount: %.2f
                Fraud score: %.0f / 100 (only mention if the claim is referred for review)
                """.formatted(decision, reasons, coverage,
                Data.str(Data.map(ctx, "coverage"), "clauseText", "n/a"), payable, fraud), false);
        if (ai.isPresent()) { explanation = ai.get(); source = "AI"; }
        if (explanation == null) explanation = template(decision, coverage, payable);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("decision", decision);
        out.put("reasonCodes", reasons);
        out.put("payableAmount", payable);
        out.put("explanation", explanation);
        out.put("explanationSource", source);
        return out;
    }

    private static String template(String decision, String coverage, double payable) {
        return switch (decision) {
            case "APPROVE" -> "Your claim is covered by your policy and has been approved for a payout of %.2f.".formatted(payable);
            case "REJECT" -> "NOT_COVERED".equals(coverage)
                    ? "This type of incident is excluded under your policy, so the claim cannot be paid."
                    : "After applying your policy limit and deductible, no amount is payable for this claim.";
            default -> "Your claim needs a manual review by one of our adjusters before a final decision is made.";
        };
    }
}
