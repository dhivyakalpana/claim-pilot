package com.claimpilot.orchestrator.repo;

import com.claimpilot.orchestrator.domain.ProcessedMessage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedMessageRepository extends JpaRepository<ProcessedMessage, String>
{}
