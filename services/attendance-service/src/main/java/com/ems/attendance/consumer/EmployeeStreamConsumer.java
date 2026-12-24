package com.ems.attendance.consumer;

import com.ems.attendance.config.KafkaConfig;
import com.ems.attendance.event.EmployeeChangedEvent;
import com.ems.attendance.service.EmployeeSnapshotService;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.util.Set;

@Component
public class EmployeeStreamConsumer {

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final EmployeeSnapshotService employeeSnapshotService;

    public EmployeeStreamConsumer(
            ObjectMapper objectMapper,
            Validator validator,
            EmployeeSnapshotService employeeSnapshotService) {

        this.objectMapper = objectMapper;
        this.validator = validator;
        this.employeeSnapshotService = employeeSnapshotService;
    }

    @KafkaListener(topics = KafkaConfig.EMPLOYEE_EVENTS_TOPIC)
    public void consumeEmployeeChangedEvent(String message) {

        // Step 1: Convert JSON into Event DTO
        EmployeeChangedEvent event = objectMapper.readValue(
                message,
                EmployeeChangedEvent.class
        );

        // Step 2: Reject incomplete events. Throwing sends the event
        // to the dead-letter topic.
        Set<ConstraintViolation<EmployeeChangedEvent>> violations =
                validator.validate(event);

        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(
                    "Invalid employee changed event", violations);
        }

        // Step 3: Update the local copy of the employee
        employeeSnapshotService.apply(event);
    }
}
