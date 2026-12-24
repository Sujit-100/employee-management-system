package com.ems.employee_management_system.event;

public record EmployeeCreatedEvent(
        String eventId,
        Long employeeId,
        String name,
        String email
) {
}