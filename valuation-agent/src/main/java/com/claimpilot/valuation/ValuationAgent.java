package com.claimpilot.valuation;

import com.claimpilot.common.*;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** payable = min(claimed, policy limit) - deductible, never below zero; zero when not covered. */
@Component
public class ValuationAgent {
    private final AgentReplier replier;

    public ValuationAgent(AgentReplier replier) { this.replier = replier; }

    @KafkaListener(topics = Topics.CMD_VALUATION)
    public void onCommand(String payload) { replier.run(Step.VALUATION, payload, this::process); }

    Map<String, Object> process(Map<String, Object> ctx) {
        Map<String, Object> coverage = Data.map(ctx, "coverage");
        double claimed = Data.num(ctx, "claimedAmount", 0);
        double limit = Data.num(coverage, "maxAmount", 0);
        double deductible = Data.num(coverage, "deductible", 0);
        boolean covered = "COVERED".equals(Data.str(coverage, "status", ""));

        double capped = Math.min(claimed, limit);
        double payable = covered ? Math.max(0, capped - deductible) : 0;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("claimedAmount", round(claimed));
        out.put("policyLimit", round(limit));
        out.put("deductible", round(deductible));
        out.put("cappedByLimit", covered && claimed > limit);
        out.put("payableAmount", round(payable));
        return out;
    }

    private static double round(double v) { return Math.round(v * 100.0) / 100.0; }
}
