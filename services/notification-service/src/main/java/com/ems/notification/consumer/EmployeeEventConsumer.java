package com.ems.notification.consumer;

import com.ems.notification.config.RabbitMQConfig;
import com.ems.notification.event.EmployeeCreatedEvent;
import com.ems.notification.dto.NotificationRequest;
import com.ems.notification.service.NotificationService;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.util.Set;

@Component
public class EmployeeEventConsumer {

    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;
    private final Validator validator;

    public EmployeeEventConsumer(
            ObjectMapper objectMapper,
            NotificationService notificationService,
            Validator validator) {

        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
        this.validator = validator;
    }

    @RabbitListener(queues = RabbitMQConfig.QUEUE)
    public void consumeEmployeeCreatedEvent(String message) {

        // Step 1: Receive JSON message
        System.out.println("Received employee event: " + message);

        // Step 2: Convert JSON into Event DTO
        EmployeeCreatedEvent event = objectMapper.readValue(
                message,
                EmployeeCreatedEvent.class
        );

        // Step 3: Reject incomplete events. Throwing sends the message
        // to the dead-letter queue once the retries are used up.
        Set<ConstraintViolation<EmployeeCreatedEvent>> violations =
                validator.validate(event);

        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(
                    "Invalid employee created event", violations);
        }

        // Step 4: Prepare welcome notification
        NotificationRequest request = new NotificationRequest(
                event.email(),
                "Welcome to the company!",
                "Hello " + event.name()
                        + ", welcome to our organization. "
                        + "Your employee ID is " + event.employeeId(),
                "EMAIL"
        );

        // Step 5: Process notification
        notificationService.sendNotification(request);

        System.out.println(
                "Welcome notification processed for employee: "
                        + event.employeeId()
        );
    }
}