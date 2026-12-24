package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Uses an in-memory Kafka broker, so Docker is not needed
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:employee_kafka",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"
})
@EmbeddedKafka(partitions = 3, topics = "employee.events")
class EmployeeKafkaIntegrationTest {

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private ObjectMapper objectMapper;

    // No RabbitMQ broker is needed for this test
    @MockitoBean
    private EmployeeEventPublisher employeeEventPublisher;

    @Test
    void shouldStreamEmployeeLifecycleInOrder() {

        EmployeeRequest request = new EmployeeRequest();
        request.setName("Asha");
        request.setEmail("asha.kafka@example.com");
        request.setSalary(100.0);
        request.setDepartment("IT");

        Long id = employeeService.addEmployee(request).getId();
        request.setDepartment("HR");
        employeeService.updateEmployee(id, request);
        employeeService.deleteEmployee(id);

        List<ConsumerRecord<String, String>> records = readRecords(3);

        List<String> types = new ArrayList<>();
        for (ConsumerRecord<String, String> record : records) {

            JsonNode json = objectMapper.readTree(record.value());
            types.add(json.get("eventType").asString());

            assertEquals(id.toString(), record.key());
            assertEquals(records.get(0).partition(), record.partition());
            assertFalse(json.has("salary"));
            assertFalse(json.has("email"));
        }

        assertEquals(List.of("CREATED", "UPDATED", "DELETED"), types);
    }

    private List<ConsumerRecord<String, String>> readRecords(int expected) {

        List<ConsumerRecord<String, String>> records = new ArrayList<>();

        try (Consumer<String, String> consumer =
                     new DefaultKafkaConsumerFactory<>(
                             KafkaTestUtils.consumerProps(broker, "test", false),
                             new StringDeserializer(),
                             new StringDeserializer()).createConsumer()) {

            broker.consumeFromAnEmbeddedTopic(consumer, "employee.events");

            KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(20), expected)
                    .forEach(records::add);
        }

        return records;
    }
}
