package com.ems.auth.dto;

import com.ems.auth.entity.Role;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UserAccessRequest(

        @NotNull(message = "Role is required")
        Role role,

        // Optional: the employee this user is
        @Positive(message = "Employee ID must be positive")
        Long employeeId,

        @NotNull(message = "Enabled is required")
        Boolean enabled
) {
}
