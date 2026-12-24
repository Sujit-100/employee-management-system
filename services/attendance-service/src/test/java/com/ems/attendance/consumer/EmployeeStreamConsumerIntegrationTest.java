package com.ems.attendance.consumer;

import com.ems.attendance.dto.AttendanceRequest;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.entity.EmployeeSnapshot;
import com.ems.attendance.repository.EmployeeSnapshotRepository;
import com.ems.attendance.service.AttendanceService;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

// Uses an in-memory Kafka broker, so Docker is not needed
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:attendance_kafka",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"
})
@EmbeddedKafka(partitions = 1, topics = "employee.events.dlt")
class EmployeeStreamConsumerIntegrationTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private EmployeeSnapshotRepository employeeSnapshotRepository;

    @Autowired
    private AttendanceService attendanceService;

    @Test
    void shouldRejectAttendanceAfterEmployeeIsDeleted() {

        send(7L, "CREATED", "2026-12-24T10:00:00Z");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertEquals(Optional.of(true), activeState(7L)));
        assertNotNull(attendanceService.createAttendance(
                request(7L, "2026-12-24")).id());

        send(7L, "DELETED", "2026-12-24T11:00:00Z");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertEquals(Optional.of(false), activeState(7L)));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> attendanceService.createAttendance(
                        request(7L, "2026-12-25")));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    // Employees created before Kafka was added have no local copy
    @Test
    void shouldAcceptAttendanceForUnknownEmployee() {

        assertNotNull(attendanceService.createAttendance(
                request(999L, "2026-12-24")).id());
    }

    @Test
    void shouldMoveBadEventsToDeadLetterTopicAndContinue() {

        kafkaTemplate.send("employee.events", "8", "not-json");
        kafkaTemplate.send("employee.events", "8", "{}");
        send(8L, "CREATED", "2026-12-24T10:00:00Z");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertTrue(employeeSnapshotRepository.existsById(8L)));

        List<String> deadLetters = new ArrayList<>();

        try (Consumer<String, String> consumer =
                     new DefaultKafkaConsumerFactory<>(
                             KafkaTestUtils.consumerProps(broker, "test", false),
                             new StringDeserializer(),
                             new StringDeserializer()).createConsumer()) {

            broker.consumeFromAnEmbeddedTopic(
                    consumer, "employee.events.dlt");
            KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(20), 2)
                    .forEach(record -> deadLetters.add(record.value()));
        }

        assertEquals(List.of("not-json", "{}"), deadLetters);
    }

    private Optional<Boolean> activeState(Long employeeId) {
        return employeeSnapshotRepository.findById(employeeId)
                .map(EmployeeSnapshot::isActive);
    }

    private void send(Long employeeId, String type, String occurredAt) {

        kafkaTemplate.send("employee.events", employeeId.toString(), """
                {"eventId":"e-%s","eventType":"%s","employeeId":%d,
                 "name":"Asha","department":"IT","occurredAt":"%s"}
                """.formatted(type, type, employeeId, occurredAt));
    }

    private AttendanceRequest request(Long employeeId, String date) {
        return new AttendanceRequest(employeeId, LocalDate.parse(date),
                null, null, AttendanceStatus.PRESENT);
    }
}
