package com.ems.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetRequest(

        @NotBlank(message = "Reset code is required")
        String resetCode,

        @NotBlank(message = "Password is required")
        @Size(min = 12, max = 72,
                message = "Password must have 12 to 72 characters")
        String newPassword
) {
}
