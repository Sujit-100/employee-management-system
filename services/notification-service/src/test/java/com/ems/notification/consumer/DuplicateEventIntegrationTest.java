package com.ems.notification.consumer;

import com.ems.notification.repository.ProcessedEventRepository;
import com.ems.notification.service.NotificationService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.datasource.url=jdbc:h2:mem:notification_duplicates",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.jpa.show-sql=false"
})
class DuplicateEventIntegrationTest {

    @Autowired
    private EmployeeEventConsumer consumer;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @MockitoBean
    private NotificationService notificationService;

    @Test
    void shouldSendOnlyOneNotificationForRepeatedEvent() {

        consumer.consumeEmployeeCreatedEvent(message("\"eventId\":\"e-1\","));
        consumer.consumeEmployeeCreatedEvent(message("\"eventId\":\"e-1\","));

        verify(notificationService, times(1)).sendNotification(any());
    }

    @Test
    void shouldProcessEventAgainWhenNotificationFailed() {

        when(notificationService.sendNotification(any()))
                .thenThrow(new IllegalStateException("mail server down"))
                .thenReturn(null);

        assertThrows(IllegalStateException.class, () ->
                consumer.consumeEmployeeCreatedEvent(
                        message("\"eventId\":\"e-2\",")));
        assertFalse(processedEventRepository.existsById("e-2"));

        consumer.consumeEmployeeCreatedEvent(message("\"eventId\":\"e-2\","));

        verify(notificationService, times(2)).sendNotification(any());
        assertTrue(processedEventRepository.existsById("e-2"));
    }

    // Messages already in the queue when the outbox was added
    @Test
    void shouldAcceptOldMessageWithoutEventId() {

        consumer.consumeEmployeeCreatedEvent(message(""));

        verify(notificationService, times(1)).sendNotification(any());
    }

    private String message(String eventId) {
        return "{" + eventId + "\"employeeId\":7,\"name\":\"Asha\","
                + "\"email\":\"asha@example.com\"}";
    }
}
