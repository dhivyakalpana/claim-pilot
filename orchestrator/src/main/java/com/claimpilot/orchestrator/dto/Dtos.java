package com.claimpilot.orchestrator.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Dtos {
    private Dtos() {}

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record RegisterRequest(@Size(min = 3, max = 50) @Pattern(regexp = "[A-Za-z0-9._-]+") String username,
                                  @Size(min = 8, max = 100) String password) {}
    public record AuthResponse(String token, String username, String role) {}

    public record SubmitClaimRequest(@NotBlank @Size(max = 50) String policyNumber,
                                     LocalDate policyStartDate,
                                     @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal claimedAmount,
                                     @NotBlank @Size(max = 4000) String description) {}

    public record ReviewRequest(boolean approve, @Size(max = 1000) String note) {}

    public record AuditView(LocalDateTime at, String actor, String action, String detail) {}

    public record ClaimView(UUID id, String claimant, String policyNumber, BigDecimal claimedAmount, String description,
                            String status, String decision, String explanation, BigDecimal payableAmount,
                            LocalDateTime createdAt, LocalDateTime updatedAt,
                            Map<String, Object> context, List<AuditView> audit) {}
}
