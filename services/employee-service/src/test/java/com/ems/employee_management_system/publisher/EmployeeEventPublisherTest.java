package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.event.EmployeeCreatedEvent;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.net.ConnectException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

class EmployeeEventPublisherTest {

    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);

    private final EmployeeEventPublisher publisher =
            new EmployeeEventPublisher(
                    rabbitTemplate, JsonMapper.builder().build());

    private final EmployeeCreatedEvent event =
            new EmployeeCreatedEvent(1L, "Asha", "asha@example.com");

    @Test
    void shouldPublishEventAsJson() {

        publisher.publishEmployeeCreatedEvent(event);

        // Literals on purpose: notification-service relies on these names
        verify(rabbitTemplate).convertAndSend(
                eq("employee.exchange"),
                eq("employee.created"),
                (Object) contains("\"employeeId\":1"));
    }

    @Test
    void shouldNotFailWhenBrokerIsDown() {

        doThrow(new AmqpConnectException(new ConnectException("refused")))
                .when(rabbitTemplate)
                .convertAndSend(anyString(), anyString(), any(Object.class));

        assertDoesNotThrow(
                () -> publisher.publishEmployeeCreatedEvent(event));

        verify(rabbitTemplate)
                .convertAndSend(anyString(), anyString(), any(Object.class));
    }
}
