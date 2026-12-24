package com.ems.attendance.config;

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

    public static final String EMPLOYEE_EVENTS_TOPIC = "employee.events";

    public static final String ATTENDANCE_COMMANDS_TOPIC =
            "onboarding.attendance.commands";

    public static final String REPLIES_TOPIC = "onboarding.replies";

    public static final String DEAD_LETTER_SUFFIX = ".dlt";

    // Same definitions as in employee-service, so either can start first.
    // The dead-letter topics hold events that could not be processed.
    @Bean
    public KafkaAdmin.NewTopics attendanceTopics() {
        return new KafkaAdmin.NewTopics(
                topic(EMPLOYEE_EVENTS_TOPIC, 3),
                topic(EMPLOYEE_EVENTS_TOPIC + DEAD_LETTER_SUFFIX, 1),
                topic(ATTENDANCE_COMMANDS_TOPIC, 3),
                topic(ATTENDANCE_COMMANDS_TOPIC + DEAD_LETTER_SUFFIX, 1),
                topic(REPLIES_TOPIC, 3));
    }

    private NewTopic topic(String name, int partitions) {
        return TopicBuilder.name(name)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    // Employee events: retry twice, one second apart, then move the event
    // to the dead-letter topic.
    // Onboarding commands: retry every 5 seconds until it works, because
    // the onboarding would never finish without an answer.
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate) {

        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, ex) -> new TopicPartition(
                                record.topic() + DEAD_LETTER_SUFFIX, 0));

        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2));

        errorHandler.setBackOffFunction((record, ex) ->
                ATTENDANCE_COMMANDS_TOPIC.equals(record.topic())
                        ? new FixedBackOff(
                                5000L, FixedBackOff.UNLIMITED_ATTEMPTS)
                        : null);

        // Bad content never gets better, so skip the retries
        errorHandler.addNotRetryableExceptions(
                JacksonException.class,
                ConstraintViolationException.class);

        return errorHandler;
    }
}
