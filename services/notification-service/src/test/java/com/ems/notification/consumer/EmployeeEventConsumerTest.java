package com.ems.notification.consumer;

import com.ems.notification.dto.NotificationRequest;
import com.ems.notification.repository.ProcessedEventRepository;
import com.ems.notification.service.NotificationService;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployeeEventConsumerTest {

    private final NotificationService notificationService =
            mock(NotificationService.class);

    private final ProcessedEventRepository processedEventRepository =
            mock(ProcessedEventRepository.class);

    private final EmployeeEventConsumer consumer = new EmployeeEventConsumer(
            JsonMapper.builder().build(),
            notificationService,
            Validation.buildDefaultValidatorFactory().getValidator(),
            processedEventRepository);

    @Test
    void shouldSendWelcomeNotification() {

        consumer.consumeEmployeeCreatedEvent(
                "{\"employeeId\":7,\"name\":\"Asha\",\"email\":\"asha@example.com\"}");

        ArgumentCaptor<NotificationRequest> captor =
                ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notificationService).sendNotification(captor.capture());

        assertEquals("asha@example.com", captor.getValue().recipient());
        assertTrue(captor.getValue().message().contains("Asha"));
        assertTrue(captor.getValue().message().contains("7"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"name\":\"Asha\",\"email\":\"asha@example.com\"}",
            "{\"employeeId\":7,\"name\":\" \",\"email\":\"asha@example.com\"}",
            "{\"employeeId\":7,\"name\":\"Asha\"}",
            "{\"employeeId\":7,\"name\":\"Asha\",\"email\":\"not-an-email\"}"
    })
    void shouldRejectInvalidEvent(String message) {

        assertThrows(ConstraintViolationException.class,
                () -> consumer.consumeEmployeeCreatedEvent(message));

        verifyNoInteractions(notificationService);
    }

    // Must throw so the listener retries and then dead-letters the message
    @Test
    void shouldThrowOnMalformedMessage() {

        assertThrows(JacksonException.class,
                () -> consumer.consumeEmployeeCreatedEvent("not-json"));

        verifyNoInteractions(notificationService);
    }
}
