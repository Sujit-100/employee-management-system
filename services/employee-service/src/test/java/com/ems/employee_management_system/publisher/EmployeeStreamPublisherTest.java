package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.event.EmployeeChangedEvent;
import com.ems.employee_management_system.event.EmployeeEventType;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

class EmployeeStreamPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafkaTemplate =
            mock(KafkaTemplate.class);

    private final EmployeeStreamPublisher publisher =
            new EmployeeStreamPublisher(
                    kafkaTemplate, JsonMapper.builder().build());

    private final EmployeeChangedEvent event = new EmployeeChangedEvent(
            "e-1", EmployeeEventType.CREATED, 7L, "Asha", "IT", Instant.now());

    @Test
    void shouldNotFailWhenKafkaIsUnreachable() {

        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenThrow(new KafkaException("unreachable"));

        assertDoesNotThrow(
                () -> publisher.publishEmployeeChangedEvent(event));
    }

    @Test
    void shouldNotFailWhenSendFailsLater() {

        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(
                        new KafkaException("timed out")));

        assertDoesNotThrow(
                () -> publisher.publishEmployeeChangedEvent(event));
    }
}
