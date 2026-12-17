package com.claimpilot.orchestrator.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "claim")
public class Claim {
    @Id
    private UUID id;
    @Column(nullable = false)
    private String claimant;
    @Column(name = "policy_number", nullable = false)
    private String policyNumber;
    @Column(name = "policy_start_date")
    private LocalDate policyStartDate;
    @Column(name = "claimed_amount", nullable = false)
    private BigDecimal claimedAmount;
    @Column(nullable = false)
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ClaimStatus status;
    @Column(nullable = false)
    private String context;
    private String decision;
    private String explanation;
    @Column(name = "payable_amount")
    private BigDecimal payableAmount;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    @Version
    private Long version;

    protected Claim() {}

    public Claim(UUID id, String claimant, String policyNumber, LocalDate policyStartDate, BigDecimal claimedAmount, String description) {
        this.id = id;
        this.claimant = claimant;
        this.policyNumber = policyNumber;
        this.policyStartDate = policyStartDate;
        this.claimedAmount = claimedAmount;
        this.description = description;
        this.status = ClaimStatus.SUBMITTED;
        this.context = "{}";
    }

    public void touch() { this.updatedAt = LocalDateTime.now(); }

    public UUID getId() { return id; }
    public String getClaimant() { return claimant; }
    public String getPolicyNumber() { return policyNumber; }
    public LocalDate getPolicyStartDate() { return policyStartDate; }
    public BigDecimal getClaimedAmount() { return claimedAmount; }
    public String getDescription() { return description; }
    public ClaimStatus getStatus() { return status; }
    public void setStatus(ClaimStatus status) { this.status = status; touch(); }
    public String getContext() { return context; }
    public void setContext(String context) { this.context = context; touch(); }
    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public BigDecimal getPayableAmount() { return payableAmount; }
    public void setPayableAmount(BigDecimal payableAmount) { this.payableAmount = payableAmount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
