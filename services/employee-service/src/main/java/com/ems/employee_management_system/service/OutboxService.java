package com.ems.employee_management_system.service;

import com.ems.employee_management_system.config.KafkaConfig;
import com.ems.employee_management_system.entity.OutboxDestination;
import com.ems.employee_management_system.entity.OutboxEvent;
import com.ems.employee_management_system.event.AttendanceCommand;
import com.ems.employee_management_system.event.EmployeeChangedEvent;
import com.ems.employee_management_system.event.EmployeeCreatedEvent;
import com.ems.employee_management_system.event.PayrollCommand;
import com.ems.employee_management_system.repository.OutboxEventRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

// MANDATORY: fails when there is no surrounding transaction, because an
// event must always be saved together with the employee change
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {

        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    // Welcome notification, sent through RabbitMQ
    public void saveEmployeeCreatedEvent(EmployeeCreatedEvent event) {
        save(OutboxDestination.RABBITMQ, null,
                event.eventId(), event.employeeId(), event);
    }

    // Employee stream, sent through Kafka
    public void saveEmployeeChangedEvent(EmployeeChangedEvent event) {
        save(OutboxDestination.KAFKA, KafkaConfig.EMPLOYEE_EVENTS_TOPIC,
                event.eventId(), event.employeeId(), event);
    }

    // Onboarding step for payroll-service, sent through Kafka
    public void savePayrollCommand(PayrollCommand command) {
        save(OutboxDestination.KAFKA, KafkaConfig.PAYROLL_COMMANDS_TOPIC,
                UUID.randomUUID().toString(), command.employeeId(), command);
    }

    // Onboarding step for attendance-service, sent through Kafka
    public void saveAttendanceCommand(AttendanceCommand command) {
        save(OutboxDestination.KAFKA, KafkaConfig.ATTENDANCE_COMMANDS_TOPIC,
                UUID.randomUUID().toString(), command.employeeId(), command);
    }

    private void save(OutboxDestination destination, String topic,
                      String eventId, Long employeeId, Object event) {

        OutboxEvent outboxEvent = new OutboxEvent();

        outboxEvent.setEventId(eventId);
        outboxEvent.setDestination(destination);
        outboxEvent.setTopic(topic);
        outboxEvent.setEmployeeId(employeeId);
        outboxEvent.setPayload(objectMapper.writeValueAsString(event));
        outboxEvent.setCreatedAt(Instant.now());

        outboxEventRepository.save(outboxEvent);
    }
}
