package com.ems.notification.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record NotificationRequest(

        @NotBlank
        String recipient,

        @NotBlank
        String subject,

        @NotBlank
        String message,

        @NotBlank
        String channel
) {}