package com.claimpilot.orchestrator.web;

import com.claimpilot.orchestrator.dto.Dtos.*;
import com.claimpilot.orchestrator.service.ClaimEvents;
import com.claimpilot.orchestrator.service.ClaimService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/claims")
public class ClaimController {
    private final ClaimService service;
    private final ClaimEvents events;

    public ClaimController(ClaimService service, ClaimEvents events) {
        this.service = service;
        this.events = events;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ClaimView submit(Authentication auth, @Valid @RequestBody SubmitClaimRequest r) {
        return service.submit(auth.getName(), r);
    }

    @GetMapping
    public List<ClaimView> list(Authentication auth) { return service.list(auth.getName(), isStaff(auth)); }

    @GetMapping("/{id}")
    public ClaimView get(Authentication auth, @PathVariable UUID id) { return service.get(id, auth.getName(), isStaff(auth)); }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(Authentication auth) { return events.subscribe(auth.getName(), isStaff(auth)); }

    @PutMapping("/{id}/review")
    public ClaimView review(Authentication auth, @PathVariable UUID id, @Valid @RequestBody ReviewRequest r) {
        return service.review(id, auth.getName(), r);
    }

    private static boolean isStaff(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADJUSTER") || a.getAuthority().equals("ROLE_ADMIN"));
    }
}
