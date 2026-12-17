package com.claimpilot.orchestrator.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "audit_entry")
public class AuditEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "claim_id", nullable = false)
    private UUID claimId;
    @Column(nullable = false)
    private LocalDateTime at = LocalDateTime.now();
    @Column(nullable = false)
    private String actor;
    @Column(nullable = false)
    private String action;
    private String detail;

    protected AuditEntry() {}

    public AuditEntry(UUID claimId, String actor, String action, String detail) {
        this.claimId = claimId;
        this.actor = actor;
        this.action = action;
        this.detail = detail;
    }

    public Long getId() { return id; }
    public UUID getClaimId() { return claimId; }
    public LocalDateTime getAt() { return at; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getDetail() { return detail; }
}
