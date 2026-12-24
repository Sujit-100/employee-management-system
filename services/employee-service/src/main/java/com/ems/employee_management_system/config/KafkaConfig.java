package com.ems.employee_management_system.config;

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

    public static final String PAYROLL_COMMANDS_TOPIC =
            "onboarding.payroll.commands";

    public static final String ATTENDANCE_COMMANDS_TOPIC =
            "onboarding.attendance.commands";

    public static final String REPLIES_TOPIC = "onboarding.replies";

    public static final String DEAD_LETTER_SUFFIX = ".dlt";

    // Created on startup if they do not exist yet
    @Bean
    public KafkaAdmin.NewTopics employeeTopics() {
        return new KafkaAdmin.NewTopics(
                topic(EMPLOYEE_EVENTS_TOPIC, 3),
                topic(PAYROLL_COMMANDS_TOPIC, 3),
                topic(ATTENDANCE_COMMANDS_TOPIC, 3),
                topic(REPLIES_TOPIC, 3),
                topic(REPLIES_TOPIC + DEAD_LETTER_SUFFIX, 1));
    }

    private NewTopic topic(String name, int partitions) {
        return TopicBuilder.name(name)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    // A reply must not be lost, or the onboarding would never finish.
    // So it is tried again every 5 seconds until it works. Only unreadable
    // replies go to the dead-letter topic.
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
