package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.config.RabbitMQConfig;
import com.ems.employee_management_system.exception.EventPublishException;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class EmployeeEventPublisher {

    private static final long CONFIRM_TIMEOUT_SECONDS = 5;

    private final RabbitTemplate rabbitTemplate;

    public EmployeeEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    // Returns only when RabbitMQ has stored the message in a queue
    public void publish(String eventId, String message) {

        CorrelationData correlation = new CorrelationData(eventId);

        try {
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.EXCHANGE,
                    RabbitMQConfig.ROUTING_KEY,
                    message,
                    correlation
            );

            CorrelationData.Confirm confirm = correlation.getFuture()
                    .get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (!confirm.ack()) {
                throw new EventPublishException(
                        "RabbitMQ rejected the message: " + confirm.reason());
            }

            // RabbitMQ also confirms messages that no queue received
            if (correlation.getReturned() != null) {
                throw new EventPublishException(
                        "RabbitMQ found no queue for the message");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EventPublishException("Interrupted", ex);
        } catch (TimeoutException ex) {
            throw new EventPublishException(
                    "RabbitMQ did not confirm in time", ex);
        } catch (AmqpException | ExecutionException ex) {
            throw new EventPublishException(
                    "RabbitMQ send failed: " + ex.getMessage(), ex);
        }
    }
}
