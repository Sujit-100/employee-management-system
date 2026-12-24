package com.ems.notification.controller;

import com.ems.notification.dto.NotificationRequest;
import com.ems.notification.dto.NotificationResponse;
import com.ems.notification.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("hasAnyRole('ADMIN', 'HR')")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NotificationResponse sendNotification(
            @Valid @RequestBody NotificationRequest request) {

        return notificationService.sendNotification(request);
    }

    @GetMapping("/health")
    @PreAuthorize("permitAll()")
    public String healthCheck() {
        return "Notification Service is running!";
    }
}