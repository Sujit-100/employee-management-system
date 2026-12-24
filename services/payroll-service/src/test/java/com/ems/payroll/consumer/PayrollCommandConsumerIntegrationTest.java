package com.ems.payroll.consumer;

import com.ems.payroll.repository.PayrollRepository;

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
        "spring.datasource.url=jdbc:h2:mem:payroll_kafka",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"
})
@EmbeddedKafka(partitions = 1, topics = "test.unused")
class PayrollCommandConsumerIntegrationTest {

    private static final BlockingQueue<String> REPLIES =
            new LinkedBlockingQueue<>();

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private PayrollRepository payrollRepository;

    @Test
    void shouldCreateAndCancelPayrollOnlyOnce() throws Exception {

        send("s-1", "CREATE", 7, "500.0");
        assertReply("s-1", "PAYROLL_CREATED");
        assertEquals(1, payrollRepository.findByEmployeeId(7L).size());

        // The repeated command is answered but not carried out again
        send("s-1", "CREATE", 7, "500.0");
        assertReply("s-1", "PAYROLL_CREATED");
        assertEquals(1, payrollRepository.findByEmployeeId(7L).size());

        send("s-1", "CANCEL", 7, "500.0");
        assertReply("s-1", "PAYROLL_CANCELLED");
        assertEquals(0, payrollRepository.findByEmployeeId(7L).size());

        // A late repeat must not bring the cancelled payroll back
        send("s-1", "CREATE", 7, "500.0");
        assertReply("s-1", "PAYROLL_CREATED");
        assertEquals(0, payrollRepository.findByEmployeeId(7L).size());
    }

    @Test
    void shouldRejectZeroSalaryAndSurviveUnreadableCommand() throws Exception {

        kafkaTemplate.send("onboarding.payroll.commands", "8", "not-json");
        send("s-2", "CREATE", 8, "0.0");

        assertReply("s-2", "PAYROLL_REJECTED");
        assertEquals(0, payrollRepository.findByEmployeeId(8L).size());
    }

    private void send(String id, String type, int employeeId, String salary) {
        kafkaTemplate.send("onboarding.payroll.commands", "" + employeeId, """
                {"onboardingId":"%s","type":"%s","employeeId":%d,
                 "basicSalary":%s,"joiningDate":"2027-01-04"}
                """.formatted(id, type, employeeId, salary));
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
