package com.claimpilot.orchestrator.domain;

public enum ClaimStatus {
    SUBMITTED,
    INTAKE,
    COVERAGE,
    FRAUD,
    VALUATION,
    DECISION,
    AWAITING_APPROVAL,
    APPROVED,
    REJECTED,
    FAILED;

    public boolean isFinal() {
        return this == APPROVED || this == REJECTED || this == FAILED;
    }
}
