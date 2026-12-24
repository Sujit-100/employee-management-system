package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.exception.EventPublishException;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.net.ConnectException;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployeeEventPublisherTest {

    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);

    private final EmployeeEventPublisher publisher =
            new EmployeeEventPublisher(rabbitTemplate);

    @Test
    void shouldSucceedWhenBrokerConfirms() {

        brokerAnswers(correlation -> confirm(correlation, true));

        assertDoesNotThrow(() -> publisher.publish("e-1", "{}"));

        // Literals on purpose: notification-service relies on these names
        verify(rabbitTemplate).convertAndSend(
                eq("employee.exchange"),
                eq("employee.created"),
                (Object) eq("{}"),
                any(CorrelationData.class));
    }

    @Test
    void shouldFailWhenBrokerRejects() {

        brokerAnswers(correlation -> confirm(correlation, false));

        assertThrows(EventPublishException.class,
                () -> publisher.publish("e-1", "{}"));
    }

    @Test
    void shouldFailWhenNoQueueReceivesTheMessage() {

        brokerAnswers(correlation -> {
            correlation.setReturned(new ReturnedMessage(
                    new Message(new byte[0]), 312, "NO_ROUTE", "x", "y"));
            confirm(correlation, true);
        });

        assertThrows(EventPublishException.class,
                () -> publisher.publish("e-1", "{}"));
    }

    @Test
    void shouldFailWhenBrokerIsDown() {

        brokerAnswers(correlation -> {
            throw new AmqpConnectException(new ConnectException("refused"));
        });

        assertThrows(EventPublishException.class,
                () -> publisher.publish("e-1", "{}"));
    }

    private void confirm(CorrelationData correlation, boolean ack) {
        correlation.getFuture().complete(
                new CorrelationData.Confirm(ack, null));
    }

    private void brokerAnswers(Consumer<CorrelationData> answer) {

        doAnswer(invocation -> {
            answer.accept(invocation.getArgument(3));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                anyString(), anyString(), any(Object.class),
                any(CorrelationData.class));
    }
}
