package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.exception.EventPublishException;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployeeStreamPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafkaTemplate =
            mock(KafkaTemplate.class);

    private final EmployeeStreamPublisher publisher =
            new EmployeeStreamPublisher(kafkaTemplate);

    @Test
    void shouldSucceedWhenKafkaConfirms() {

        when(kafkaTemplate.send("employee.events", "7", "{}"))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertDoesNotThrow(() -> publisher.publish("employee.events", 7L, "{}"));
    }

    @Test
    void shouldFailWhenKafkaIsUnreachable() {

        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenThrow(new KafkaException("unreachable"));

        assertThrows(EventPublishException.class,
                () -> publisher.publish("employee.events", 7L, "{}"));
    }

    @Test
    void shouldFailWhenKafkaDoesNotConfirm() {

        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(
                        new KafkaException("timed out")));

        assertThrows(EventPublishException.class,
                () -> publisher.publish("employee.events", 7L, "{}"));
    }
}
