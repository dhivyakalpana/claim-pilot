package com.claimpilot.orchestrator.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "processed_message")
public class ProcessedMessage {
    @Id
    @Column(name = "message_id")
    private String messageId;
    @Column(name = "processed_at", nullable = false)
    private LocalDateTime processedAt = LocalDateTime.now();

    protected ProcessedMessage() {}
    public ProcessedMessage(String messageId) { this.messageId = messageId; }
    public String getMessageId() { return messageId; }
}
