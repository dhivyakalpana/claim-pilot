package com.claimpilot.orchestrator.service;

import com.claimpilot.orchestrator.dto.Dtos.ClaimView;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Server-Sent Events hub: pushes live claim/agent progress to the dashboard. Claimants only see their own claims. */
@Component
public class ClaimEvents {
    private record Subscriber(String username, boolean staff, SseEmitter emitter) {}

    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();
    private final ObjectMapper mapper;

    public ClaimEvents(ObjectMapper mapper) { this.mapper = mapper; }

    public SseEmitter subscribe(String username, boolean staff) {
        SseEmitter emitter = new SseEmitter(0L);
        Subscriber s = new Subscriber(username, staff, emitter);
        subscribers.add(s);
        Runnable remove = () -> subscribers.remove(s);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        try { emitter.send(SseEmitter.event().comment("connected")); } catch (IOException e) { remove.run(); }
        return emitter;
    }

    public void publish(ClaimView view) {
        String json;
        try { json = mapper.writeValueAsString(view); } catch (IOException e) { return; }
        for (Subscriber s : subscribers) {
            if (s.staff() || s.username().equals(view.claimant())) {
                try {
                    s.emitter().send(SseEmitter.event().name("claim").data(json, MediaType.APPLICATION_JSON));
                } catch (Exception e) { subscribers.remove(s); }
            }
        }
    }

    @Scheduled(fixedRate = 25_000)
    void heartbeat() {
        for (Subscriber s : subscribers) {
            try { s.emitter().send(SseEmitter.event().comment("ping")); } catch (Exception e) { subscribers.remove(s); }
        }
    }
}
