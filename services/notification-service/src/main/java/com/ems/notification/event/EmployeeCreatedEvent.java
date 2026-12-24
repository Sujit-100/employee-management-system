package com.ems.notification.event;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EmployeeCreatedEvent(
        // Missing in messages sent before the outbox was added
        @Size(min = 1, max = 36) String eventId,
        @NotNull Long employeeId,
        @NotBlank String name,
        @NotBlank @Email String email
) {
}