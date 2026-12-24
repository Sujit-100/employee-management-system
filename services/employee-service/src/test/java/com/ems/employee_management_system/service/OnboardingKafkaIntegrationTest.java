package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.OnboardingRequest;
import com.ems.employee_management_system.entity.OnboardingStatus;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.LocalDate;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

// The real outbox and listener with an in-memory Kafka broker. The other
// two services are played by FakeServices.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:employee_onboarding_kafka",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"
})
@EmbeddedKafka(partitions = 1, topics = "test.unused")
class OnboardingKafkaIntegrationTest {

    @Autowired
    private OnboardingService onboardingService;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    // No RabbitMQ broker is needed for this test
    @MockitoBean
    private EmployeeEventPublisher employeeEventPublisher;

    @Test
    void shouldCompleteOnboardingEvenAfterUnreadableReply() {

        kafkaTemplate.send("onboarding.replies", "1", "not-json");

        OnboardingRequest request = new OnboardingRequest();
        request.setName("Asha");
        request.setEmail("asha@example.com");
        request.setSalary(100.0);
        request.setDepartment("IT");
        request.setJoiningDate(LocalDate.parse("2027-01-04"));

        String id = onboardingService.startOnboarding(request).onboardingId();

        await().atMost(Duration.ofSeconds(40)).untilAsserted(() ->
                assertEquals(OnboardingStatus.COMPLETED,
                        onboardingService.getOnboarding(id).status()));
    }

    @TestConfiguration
    static class FakeServices {

        @Autowired
        private KafkaTemplate<String, String> kafkaTemplate;

        @Autowired
        private ObjectMapper objectMapper;

        @KafkaListener(groupId = "fake-services", topics = {
                "onboarding.payroll.commands",
                "onboarding.attendance.commands"})
        void answer(ConsumerRecord<String, String> record) {

            JsonNode command = objectMapper.readTree(record.value());
            boolean payroll = record.topic().contains("payroll");

            // Attendance must not see the salary
            assertEquals(payroll, command.has("basicSalary"));

            kafkaTemplate.send("onboarding.replies", record.key(), """
                    {"onboardingId":"%s","type":"%s"}
                    """.formatted(
                    command.get("onboardingId").asString(),
                    payroll ? "PAYROLL_CREATED" : "ATTENDANCE_REGISTERED"));
        }
    }
}
