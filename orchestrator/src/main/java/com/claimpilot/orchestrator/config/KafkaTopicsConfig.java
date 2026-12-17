package com.claimpilot.orchestrator.config;

import com.claimpilot.common.Step;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
public class KafkaTopicsConfig {
    /** Declares one command and one event topic per step; Spring's KafkaAdmin creates any that are missing. */
    @Bean
    KafkaAdmin.NewTopics claimPilotTopics() {
        java.util.List<NewTopic> topics = new java.util.ArrayList<>();
        for (Step s : Step.values()) {
            topics.add(TopicBuilder.name(s.cmdTopic()).partitions(3).replicas(1).build());
            topics.add(TopicBuilder.name(s.evtTopic()).partitions(3).replicas(1).build());
        }
        return new KafkaAdmin.NewTopics(topics.toArray(new NewTopic[0]));
    }
}
