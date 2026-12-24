package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.config.KafkaConfig;
import com.ems.employee_management_system.exception.EventPublishException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class EmployeeStreamPublisher {

    // Longer than delivery.timeout.ms, so Kafka gives up before we do
    private static final long CONFIRM_TIMEOUT_SECONDS = 10;

    private final KafkaTemplate<String, String> kafkaTemplate;

    public EmployeeStreamPublisher(
            KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    // Returns only when Kafka has stored the event
    public void publish(Long employeeId, String message) {

        // Same key = same partition, so one employee's events stay in order
        String key = String.valueOf(employeeId);

        try {
            kafkaTemplate.send(KafkaConfig.EMPLOYEE_EVENTS_TOPIC, key, message)
                    .get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EventPublishException("Interrupted", ex);
        } catch (TimeoutException ex) {
            throw new EventPublishException(
                    "Kafka did not confirm in time", ex);
        } catch (KafkaException | ExecutionException ex) {
            throw new EventPublishException(
                    "Kafka send failed: " + ex.getMessage(), ex);
        }
    }
}
