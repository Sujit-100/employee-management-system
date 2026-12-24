package com.ems.employee_management_system.event;

import java.time.Instant;

// Salary and email are left out on purpose: every consumer can read this
public record EmployeeChangedEvent(
        String eventId,
        EmployeeEventType eventType,
        Long employeeId,
        String name,
        String department,
        Instant occurredAt
) {
}
