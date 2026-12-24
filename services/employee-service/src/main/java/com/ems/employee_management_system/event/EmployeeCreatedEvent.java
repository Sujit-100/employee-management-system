package com.ems.employee_management_system.event;

public record EmployeeCreatedEvent(
        Long employeeId,
        String name,
        String email
) {
}