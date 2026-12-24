package com.ems.notification.event;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record EmployeeCreatedEvent(
        @NotNull Long employeeId,
        @NotBlank String name,
        @NotBlank @Email String email
) {
}