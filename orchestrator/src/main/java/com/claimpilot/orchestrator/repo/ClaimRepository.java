package com.claimpilot.orchestrator.repo;

import com.claimpilot.orchestrator.domain.Claim;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ClaimRepository extends JpaRepository<Claim, UUID> {
    List<Claim> findByClaimantOrderByCreatedAtDesc(String claimant);
    List<Claim> findAllByOrderByCreatedAtDesc();
}
