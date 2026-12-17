package com.claimpilot.intake;

import com.claimpilot.common.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts structured facts (incident type, date, summary) from the free-text claim. Gemini first, keyword rules as fallback. */
@Component
public class IntakeAgent {
    static final Set<String> TYPES = Set.of("FIRE", "THEFT", "WATER_DAMAGE", "COLLISION", "NATURAL_DISASTER",
            "WEAR_AND_TEAR", "INTENTIONAL_DAMAGE", "WAR", "OTHER");
    private static final Pattern ISO_DATE = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");

    private final AgentReplier replier;
    private final GeminiClient gemini;

    public IntakeAgent(AgentReplier replier, GeminiClient gemini) {
        this.replier = replier;
        this.gemini = gemini;
    }

    @KafkaListener(topics = Topics.CMD_INTAKE)
    public void onCommand(String payload) { replier.run(Step.INTAKE, payload, this::process); }

    Map<String, Object> process(Map<String, Object> ctx) {
        String description = Data.str(ctx, "description", "");
        Map<String, Object> out = new LinkedHashMap<>();

        Optional<JsonNode> ai = gemini.generateJson("""
                Extract facts from this insurance claim description. Reply with JSON only:
                {"incidentType": one of %s, "incidentDate": "YYYY-MM-DD" or null, "summary": "max 200 chars"}
                Use OTHER if unsure. Never invent a date that is not stated.
                Claim description: %s
                """.formatted(TYPES, description));
        if (ai.isPresent()) {
            String type = ai.get().path("incidentType").asText("").toUpperCase();
            String date = validDate(ai.get().path("incidentDate").asText(null));
            if (TYPES.contains(type)) {
                out.put("incidentType", type);
                out.put("incidentDate", date);
                out.put("summary", truncate(ai.get().path("summary").asText(description), 200));
                out.put("source", "AI");
                return out;
            }
        }
        out.put("incidentType", classify(description));
        Matcher m = ISO_DATE.matcher(description);
        out.put("incidentDate", m.find() ? validDate(m.group(1)) : null);
        out.put("summary", truncate(description, 200));
        out.put("source", "RULES");
        return out;
    }

    static String classify(String text) {
        String t = text.toLowerCase();
        if (has(t, "deliberate", "intentional", "on purpose")) return "INTENTIONAL_DAMAGE";
        if (has(t, "war ", "invasion", "military")) return "WAR";
        if (has(t, "fire", "burnt", "burned", "smoke", "flames")) return "FIRE";
        if (has(t, "stolen", "theft", "burglar", "robbery", "broke in", "break-in")) return "THEFT";
        if (has(t, "flood", "leak", "burst pipe", "water damage", "sewage")) return "WATER_DAMAGE";
        if (has(t, "collision", "collided", "crash", "accident", "rear-ended", "hit by")) return "COLLISION";
        if (has(t, "storm", "earthquake", "cyclone", "hurricane", "lightning", "tornado", "landslide")) return "NATURAL_DISASTER";
        if (has(t, "wear and tear", "worn out", "rust", "corrosion", "gradual", "old age")) return "WEAR_AND_TEAR";
        return "OTHER";
    }

    private static boolean has(String text, String... needles) {
        for (String n : needles) if (text.contains(n)) return true;
        return false;
    }

    private static String validDate(String s) {
        if (s == null || s.isBlank() || "null".equals(s)) return null;
        try { return LocalDate.parse(s).toString(); } catch (Exception e) { return null; }
    }

    private static String truncate(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }
}
