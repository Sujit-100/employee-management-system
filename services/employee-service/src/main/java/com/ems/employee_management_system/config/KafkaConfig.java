package com.ems.employee_management_system.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    public static final String EMPLOYEE_EVENTS_TOPIC = "employee.events";

    // Created on startup if it does not exist yet
    @Bean
    public NewTopic employeeEventsTopic() {
        return TopicBuilder.name(EMPLOYEE_EVENTS_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
