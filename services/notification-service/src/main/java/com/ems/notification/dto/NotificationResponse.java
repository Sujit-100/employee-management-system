package com.ems.notification.dto;

import java.time.LocalDateTime;

public record NotificationResponse(
        String recipient,
        String subject,
        String message,
        String channel,
        String status,
        LocalDateTime timestamp
) {}