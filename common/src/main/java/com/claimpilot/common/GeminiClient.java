package com.claimpilot.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Gemini REST wrapper: hard timeout, one retry, Optional.empty() on any failure so agents can fall back to rules. */
@Component
public class GeminiClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";

    private final String apiKey;
    private final String model;
    private final String embeddingModel;
    private final int embeddingDims;
    private final RestClient http;
    private final ObjectMapper mapper;

    public GeminiClient(@Value("${gemini.api-key:}") String apiKey,
                        @Value("${gemini.model:gemini-2.5-flash}") String model,
                        @Value("${gemini.embedding-model:gemini-embedding-001}") String embeddingModel,
                        @Value("${gemini.embedding-dims:768}") int embeddingDims,
                        @Value("${gemini.timeout-ms:6000}") int timeoutMs,
                        ObjectMapper mapper) {
        this.apiKey = apiKey;
        this.model = model;
        this.embeddingModel = embeddingModel;
        this.embeddingDims = embeddingDims;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(timeoutMs);
        f.setReadTimeout(timeoutMs);
        this.http = RestClient.builder().requestFactory(f).build();
    }

    public boolean enabled() { return apiKey != null && !apiKey.isBlank(); }

    public Optional<String> generate(String prompt, boolean json) {
        if (!enabled()) return Optional.empty();
        Map<String, Object> config = json
                ? Map.of("responseMimeType", "application/json", "temperature", 0.1)
                : Map.of("temperature", 0.3);
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", config);
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                JsonNode res = http.post().uri(BASE + model + ":generateContent")
                        .header("x-goog-api-key", apiKey).body(body).retrieve().body(JsonNode.class);
                String text = res == null ? "" : res.at("/candidates/0/content/parts/0/text").asText("");
                if (!text.isBlank()) return Optional.of(text.trim());
            } catch (Exception e) {
                log.warn("Gemini generate failed (attempt {}): {}", attempt, e.getMessage());
            }
        }
        return Optional.empty();
    }

    public Optional<JsonNode> generateJson(String prompt) {
        return generate(prompt, true).flatMap(raw -> {
            try {
                String s = raw.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
                return Optional.of(mapper.readTree(s));
            } catch (Exception e) {
                log.warn("Gemini returned non-JSON output: {}", e.getMessage());
                return Optional.empty();
            }
        });
    }

    public Optional<List<Double>> embed(String text) {
        if (!enabled()) return Optional.empty();
        Map<String, Object> body = Map.of(
                "model", "models/" + embeddingModel,
                "content", Map.of("parts", List.of(Map.of("text", text))),
                "outputDimensionality", embeddingDims);
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                JsonNode res = http.post().uri(BASE + embeddingModel + ":embedContent")
                        .header("x-goog-api-key", apiKey).body(body).retrieve().body(JsonNode.class);
                JsonNode values = res == null ? null : res.at("/embedding/values");
                if (values != null && values.isArray() && values.size() == embeddingDims) {
                    List<Double> out = new ArrayList<>(values.size());
                    values.forEach(v -> out.add(v.asDouble()));
                    return Optional.of(out);
                }
            } catch (Exception e) {
                log.warn("Gemini embed failed (attempt {}): {}", attempt, e.getMessage());
            }
        }
        return Optional.empty();
    }
}
