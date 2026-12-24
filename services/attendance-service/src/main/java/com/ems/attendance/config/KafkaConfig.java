package com.ems.attendance.config;

import jakarta.validation.ConstraintViolationException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

@Configuration
public class KafkaConfig {

    public static final String EMPLOYEE_EVENTS_TOPIC = "employee.events";

    public static final String DEAD_LETTER_TOPIC = "employee.events.dlt";

    // Same definition as in employee-service, so either can start first
    @Bean
    public NewTopic employeeEventsTopic() {
        return TopicBuilder.name(EMPLOYEE_EVENTS_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }

    // Holds events that could not be processed
    @Bean
    public NewTopic employeeEventsDeadLetterTopic() {
        return TopicBuilder.name(DEAD_LETTER_TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }

    // Retry twice, one second apart, then move the event to the dead-letter
    // topic. Without this a failing event would eventually just be skipped.
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate) {

        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, ex) ->
                                new TopicPartition(DEAD_LETTER_TOPIC, 0));

        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2));

        // Bad content never gets better, so skip the retries
        errorHandler.addNotRetryableExceptions(
                JacksonException.class,
                ConstraintViolationException.class);

        return errorHandler;
    }
}
