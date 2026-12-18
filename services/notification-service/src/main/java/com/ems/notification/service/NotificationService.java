package com.ems.notification.service;

import com.ems.notification.dto.NotificationRequest;
import com.ems.notification.dto.NotificationResponse;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class NotificationService {

    public NotificationResponse sendNotification(NotificationRequest request) {

        // For now, simulate notification processing.
        System.out.println("========== NOTIFICATION ==========");
        System.out.println("Recipient: " + request.recipient());
        System.out.println("Subject: " + request.subject());
        System.out.println("Message: " + request.message());
        System.out.println("Channel: " + request.channel());
        System.out.println("==================================");

        return new NotificationResponse(
                request.recipient(),
                request.subject(),
                request.message(),
                request.channel(),
                "PROCESSED",
                LocalDateTime.now()
        );
    }
}