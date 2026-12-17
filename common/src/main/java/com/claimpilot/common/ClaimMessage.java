package com.claimpilot.common;

import java.util.Map;

/**
 * Envelope for every Kafka message. The messageId is deterministic ("claimId:STEP") for both the
 * command and its reply, so the orchestrator can drop redelivered replies (idempotent handling).
 */
public record ClaimMessage(
        String messageId,
        String claimId,
        String step,
        Map<String, Object> data)
{}
