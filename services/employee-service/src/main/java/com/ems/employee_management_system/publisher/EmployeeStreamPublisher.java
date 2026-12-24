package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.config.KafkaConfig;
import com.ems.employee_management_system.event.EmployeeChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class EmployeeStreamPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeStreamPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public EmployeeStreamPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper) {

        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishEmployeeChangedEvent(EmployeeChangedEvent event) {

        // Convert event into JSON
        String message = objectMapper.writeValueAsString(event);

        // Same key = same partition, so one employee's events stay in order
        String key = String.valueOf(event.employeeId());

        // The database change is already saved at this point, so a Kafka
        // outage must not fail the request. The event is lost in that case.
        try {
            kafkaTemplate.send(KafkaConfig.EMPLOYEE_EVENTS_TOPIC, key, message)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            logFailure(event, ex);
                        } else {
                            log.info("Employee {} event published for employee {}",
                                    event.eventType(), event.employeeId());
                        }
                    });
        } catch (KafkaException ex) {
            logFailure(event, ex);
        }
    }

    private void logFailure(EmployeeChangedEvent event, Throwable ex) {
        log.error("Employee {} event NOT published for employee {}",
                event.eventType(), event.employeeId(), ex);
    }
}
