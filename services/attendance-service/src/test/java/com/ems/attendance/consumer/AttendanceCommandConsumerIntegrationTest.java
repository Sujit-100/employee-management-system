package com.ems.attendance.consumer;

import com.ems.attendance.repository.EmployeeSnapshotRepository;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// Uses an in-memory Kafka broker, so Docker is not needed
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:attendance_onboarding",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"
})
@EmbeddedKafka(partitions = 1, topics = "test.unused")
class AttendanceCommandConsumerIntegrationTest {

    private static final BlockingQueue<String> REPLIES =
            new LinkedBlockingQueue<>();

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private EmployeeSnapshotRepository employeeSnapshotRepository;

    @Test
    void shouldRegisterOnWorkingDayAndRejectWeekend() throws Exception {

        kafkaTemplate.send("onboarding.attendance.commands", "7", "not-json");

        // Monday, sent twice
        send("s-1", 7, "2027-01-04");
        send("s-1", 7, "2027-01-04");
        assertReply("s-1", "ATTENDANCE_REGISTERED");
        assertReply("s-1", "ATTENDANCE_REGISTERED");
        assertTrue(employeeSnapshotRepository.findById(7L)
                .orElseThrow().isActive());

        // Saturday
        send("s-2", 8, "2027-01-02");
        assertReply("s-2", "ATTENDANCE_REJECTED");
        assertFalse(employeeSnapshotRepository.existsById(8L));
    }

    private void send(String id, int employeeId, String joiningDate) {
        kafkaTemplate.send("onboarding.attendance.commands", "" + employeeId,
                """
                {"onboardingId":"%s","employeeId":%d,"name":"Asha",
                 "department":"IT","joiningDate":"%s",
                 "occurredAt":"2026-12-24T10:00:00Z"}
                """.formatted(id, employeeId, joiningDate));
    }

    private void assertReply(String id, String type) throws Exception {

        String reply = REPLIES.poll(30, TimeUnit.SECONDS);

        assertNotNull(reply);
        assertTrue(reply.contains(id) && reply.contains(type), reply);
    }

    @TestConfiguration
    static class ReplyReader {

        @KafkaListener(groupId = "test", topics = "onboarding.replies")
        void read(ConsumerRecord<String, String> record) {
            REPLIES.add(record.value());
        }
    }
}
