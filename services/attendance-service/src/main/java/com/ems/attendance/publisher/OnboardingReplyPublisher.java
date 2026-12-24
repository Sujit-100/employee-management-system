package com.ems.attendance.publisher;

import com.ems.attendance.config.KafkaConfig;
import com.ems.attendance.event.OnboardingReply;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class OnboardingReplyPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OnboardingReplyPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper) {

        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    // Returns only when Kafka has stored the reply. If that fails, the
    // command is delivered again and the reply is sent once more.
    public void publish(Long employeeId, OnboardingReply reply) {

        try {
            kafkaTemplate.send(
                    KafkaConfig.REPLIES_TOPIC,
                    String.valueOf(employeeId),
                    objectMapper.writeValueAsString(reply)
            ).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException(
                    "Kafka did not confirm the reply", ex);
        }
    }
}
