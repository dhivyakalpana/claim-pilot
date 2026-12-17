package com.claimpilot.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.function.Function;

/** Shared agent plumbing: parse the command, run the agent's work, publish the reply (or an error reply). */
@Component
public class AgentReplier {
    private static final Logger log = LoggerFactory.getLogger(AgentReplier.class);

    private final KafkaTemplate<String, String> kafka;
    private final MessageCodec codec;

    public AgentReplier(KafkaTemplate<String, String> kafka, MessageCodec codec) {
        this.kafka = kafka;
        this.codec = codec;
    }

    public void run(Step step, String payload, Function<Map<String, Object>, Map<String, Object>> work) {
        ClaimMessage cmd = codec.fromJson(payload);
        Map<String, Object> result;
        try {
            result = work.apply(cmd.data());
        } catch (Exception e) {
            log.error("{} agent failed for claim {}", step, cmd.claimId(), e);
            result = Map.of("error", String.valueOf(e.getMessage()));
        }
        kafka.send(step.evtTopic(), cmd.claimId(),
                codec.toJson(new ClaimMessage(cmd.messageId(), cmd.claimId(), step.name(), result)));
    }
}
