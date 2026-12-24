package com.ems.employee_management_system.scheduler;

import com.ems.employee_management_system.entity.OutboxDestination;
import com.ems.employee_management_system.entity.OutboxEvent;
import com.ems.employee_management_system.exception.EventPublishException;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;
import com.ems.employee_management_system.publisher.EmployeeStreamPublisher;
import com.ems.employee_management_system.repository.OutboxEventRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private EmployeeEventPublisher employeeEventPublisher;

    @Mock
    private EmployeeStreamPublisher employeeStreamPublisher;

    @InjectMocks
    private OutboxPublisher outboxPublisher;

    @Test
    void shouldPublishInOrderAndMarkAsSent() {

        OutboxEvent first = event(1L);
        OutboxEvent second = event(2L);
        second.setTopic("onboarding.replies");
        pending(first, second);

        outboxPublisher.publishKafkaEvents();

        InOrder order = inOrder(employeeStreamPublisher);
        order.verify(employeeStreamPublisher).publish("employee.events", 1L, "payload-1");
        order.verify(employeeStreamPublisher).publish("onboarding.replies", 2L, "payload-2");
        assertNotNull(first.getPublishedAt());
        assertNotNull(second.getPublishedAt());
        verifyNoInteractions(employeeEventPublisher);
    }

    @Test
    void shouldKeepFailedEventAndStopToPreserveOrder() {

        OutboxEvent first = event(1L);
        OutboxEvent second = event(2L);
        second.setTopic("onboarding.replies");
        pending(first, second);
        doThrow(new EventPublishException("down"))
                .when(employeeStreamPublisher).publish("employee.events", 1L, "payload-1");

        outboxPublisher.publishKafkaEvents();

        assertNull(first.getPublishedAt());
        assertEquals(1, first.getAttempts());
        assertEquals("down", first.getLastError());
        assertTrue(first.getNextAttemptAt().isAfter(Instant.now()));
        verify(outboxEventRepository).save(first);
        verify(employeeStreamPublisher, never()).publish("onboarding.replies", 2L, "payload-2");
    }

    @Test
    void shouldNotTryAgainBeforeRetryTime() {

        OutboxEvent first = event(1L);
        first.setNextAttemptAt(Instant.now().plusSeconds(60));
        pending(first, event(2L));

        outboxPublisher.publishKafkaEvents();

        verifyNoInteractions(employeeStreamPublisher);
    }

    @Test
    void shouldLimitRetryDelayAndNeverGiveUp() {

        OutboxEvent first = event(1L);
        first.setAttempts(5000);
        pending(first);
        doThrow(new EventPublishException("down"))
                .when(employeeStreamPublisher).publish("employee.events", 1L, "payload-1");

        outboxPublisher.publishKafkaEvents();

        Duration delay = Duration.between(
                Instant.now(), first.getNextAttemptAt());
        assertTrue(delay.toSeconds() >= 25 && delay.toSeconds() <= 30);
    }

    private void pending(OutboxEvent... events) {
        when(outboxEventRepository
                .findTop100ByDestinationAndPublishedAtIsNullOrderById(
                        OutboxDestination.KAFKA))
                .thenReturn(List.of(events));
    }

    // Without a topic, like events saved before onboarding was added
    private OutboxEvent event(Long id) {

        OutboxEvent event = new OutboxEvent();
        event.setId(id);
        event.setEventId("e-" + id);
        event.setEmployeeId(id);
        event.setDestination(OutboxDestination.KAFKA);
        event.setPayload("payload-" + id);
        return event;
    }
}
