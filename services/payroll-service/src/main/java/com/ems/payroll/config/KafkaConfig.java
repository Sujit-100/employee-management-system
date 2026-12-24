package com.ems.payroll.config;

import jakarta.validation.ConstraintViolationException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

@Configuration
public class KafkaConfig {

    public static final String PAYROLL_COMMANDS_TOPIC =
            "onboarding.payroll.commands";

    public static final String REPLIES_TOPIC = "onboarding.replies";

    public static final String DEAD_LETTER_SUFFIX = ".dlt";

    // Same definitions as in employee-service, so either can start first
    @Bean
    public KafkaAdmin.NewTopics payrollTopics() {
        return new KafkaAdmin.NewTopics(
                topic(PAYROLL_COMMANDS_TOPIC, 3),
                topic(PAYROLL_COMMANDS_TOPIC + DEAD_LETTER_SUFFIX, 1),
                topic(REPLIES_TOPIC, 3));
    }

    private NewTopic topic(String name, int partitions) {
        return TopicBuilder.name(name)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    // A command must not be lost, or the onboarding would never finish.
    // So it is tried again every 5 seconds until it works. Only unreadable
    // commands go to the dead-letter topic.
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate) {

        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, ex) -> new TopicPartition(
                                record.topic() + DEAD_LETTER_SUFFIX, 0));

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                recoverer,
                new FixedBackOff(5000L, FixedBackOff.UNLIMITED_ATTEMPTS));

        errorHandler.addNotRetryableExceptions(
                JacksonException.class,
                ConstraintViolationException.class);

        return errorHandler;
    }
}
