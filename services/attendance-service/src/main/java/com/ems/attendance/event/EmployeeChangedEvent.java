package com.ems.attendance.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record EmployeeChangedEvent(
        @NotBlank String eventId,
        @NotNull EmployeeEventType eventType,
        @NotNull Long employeeId,
        @NotBlank String name,
        String department,
        @NotNull Instant occurredAt
) {
}
