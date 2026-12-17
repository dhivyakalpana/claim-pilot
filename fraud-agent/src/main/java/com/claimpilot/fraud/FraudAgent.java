package com.claimpilot.fraud;

import com.claimpilot.common.*;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Transparent rule-based fraud scoring (0-100). Deliberately not an LLM: the score must be explainable and repeatable. */
@Component
public class FraudAgent {
    private final AgentReplier replier;

    public FraudAgent(AgentReplier replier) { this.replier = replier; }

    @KafkaListener(topics = Topics.CMD_FRAUD)
    public void onCommand(String payload) { replier.run(Step.FRAUD, payload, this::process); }

    Map<String, Object> process(Map<String, Object> ctx) {
        int score = 0;
        List<String> flags = new ArrayList<>();

        double amount = Data.num(ctx, "claimedAmount", 0);
        if (amount >= 50_000) { score += 30; flags.add("Very high claimed amount (>= 50,000)"); }
        else if (amount >= 20_000) { score += 15; flags.add("High claimed amount (>= 20,000)"); }

        String incidentDate = Data.str(Data.map(ctx, "intake"), "incidentDate", null);
        String policyStart = Data.str(ctx, "policyStartDate", null);
        if (incidentDate == null) {
            score += 10; flags.add("Incident date not stated");
        } else if (policyStart != null) {
            try {
                long days = ChronoUnit.DAYS.between(LocalDate.parse(policyStart), LocalDate.parse(incidentDate));
                if (days < 0) { score += 40; flags.add("Incident predates policy start"); }
                else if (days < 30) { score += 30; flags.add("Incident within 30 days of policy start"); }
            } catch (Exception ignored) { /* unparsable dates: no signal */ }
        }

        String text = Data.str(ctx, "description", "").toLowerCase();
        int hits = 0;
        for (String k : new String[]{"cash", "no receipt", "urgent", "total loss", "no witness"}) {
            if (text.contains(k) && hits < 2) { hits++; score += 10; flags.add("Suspicious phrase: \"" + k + "\""); }
        }

        score = Math.min(score, 100);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("score", score);
        out.put("level", score >= 60 ? "HIGH" : score >= 30 ? "MEDIUM" : "LOW");
        out.put("flags", flags);
        return out;
    }
}
