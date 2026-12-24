package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.entity.OutboxDestination;
import com.ems.employee_management_system.entity.OutboxEvent;
import com.ems.employee_management_system.event.EmployeeCreatedEvent;
import com.ems.employee_management_system.exception.EventPublishException;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;
import com.ems.employee_management_system.publisher.EmployeeStreamPublisher;
import com.ems.employee_management_system.repository.EmployeeRepository;
import com.ems.employee_management_system.repository.OutboxEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.IllegalTransactionStateException;

import java.time.Duration;
import java.time.Instant;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Not @Transactional: these tests check what is really committed
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:employee_outbox",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.listener.auto-startup=false",
        "outbox.publisher.interval-ms=100"
})
class OutboxIntegrationTest {

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @MockitoSpyBean
    private OutboxService outboxService;

    @MockitoBean
    private EmployeeEventPublisher employeeEventPublisher;

    @MockitoBean
    private EmployeeStreamPublisher employeeStreamPublisher;

    @BeforeEach
    void clean() {
        outboxEventRepository.deleteAll();
        employeeRepository.deleteAll();
    }

    @Test
    void shouldSaveNothingWhenAnEventCannotBeSaved() {

        // The RabbitMQ event is saved first, then the Kafka event fails
        OutboxService spy = AopTestUtils.getUltimateTargetObject(outboxService);
        doThrow(new IllegalStateException("cannot save"))
                .when(spy).saveEmployeeChangedEvent(any());

        assertThrows(IllegalStateException.class,
                () -> employeeService.addEmployee(request()));

        assertEquals(0, employeeRepository.count());
        assertEquals(0, outboxEventRepository.count());
    }

    @Test
    void shouldRefuseToSaveEventWithoutTransaction() {

        assertThrows(IllegalTransactionStateException.class,
                () -> outboxService.saveEmployeeCreatedEvent(
                        new EmployeeCreatedEvent(
                                "e-1", 1L, "Asha", "asha@example.com")));
    }

    @Test
    void shouldDeliverAfterBrokerRecoversWithoutBlockingTheOther() {

        doThrow(new EventPublishException("Kafka is down"))
                .doNothing()
                .when(employeeStreamPublisher).publish(anyString(), anyLong(), anyString());

        Long id = employeeService.addEmployee(request()).getId();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertTrue(outboxEventRepository.findAll().stream()
                        .allMatch(event -> event.getPublishedAt() != null)));

        verify(employeeEventPublisher, times(1))
                .publish(anyString(), contains("asha@example.com"));
        verify(employeeStreamPublisher, times(2))
                .publish(eq("employee.events"), eq(id), contains("CREATED"));
    }

    @Test
    void shouldDeleteOnlyOldSentEvents() {

        Instant old = Instant.now().minus(Duration.ofDays(8));

        // A far away retry time keeps the background job from sending it
        save("sent-old", old, null);
        save("sent-new", Instant.now(), null);
        save("unsent-old", null, Instant.now().plusSeconds(600));

        assertEquals(1, outboxEventRepository.deletePublishedBefore(
                Instant.now().minus(Duration.ofDays(7))));
        assertEquals(2, outboxEventRepository.count());
    }

    private void save(String eventId, Instant publishedAt, Instant nextTry) {

        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setDestination(OutboxDestination.KAFKA);
        event.setEmployeeId(1L);
        event.setPayload("{}");
        event.setCreatedAt(Instant.now().minus(Duration.ofDays(8)));
        event.setPublishedAt(publishedAt);
        event.setNextAttemptAt(nextTry);
        outboxEventRepository.save(event);
    }

    private EmployeeRequest request() {

        EmployeeRequest request = new EmployeeRequest();
        request.setName("Asha");
        request.setEmail("asha@example.com");
        request.setSalary(100.0);
        request.setDepartment("IT");
        return request;
    }
}
