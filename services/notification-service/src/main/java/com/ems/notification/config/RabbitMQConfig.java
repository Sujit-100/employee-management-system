package com.ems.notification.config;

import org.springframework.amqp.core.AmqpTemplate;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE = "employee.exchange";

    public static final String QUEUE = "notification.queue";

    public static final String DEAD_LETTER_QUEUE = "notification.queue.dlq";

    public static final String ROUTING_KEY = "employee.created";

    // Create a durable queue
    @Bean
    public Queue notificationQueue() {
        return new Queue(QUEUE, true);
    }

    // Create a direct exchange
    @Bean
    public DirectExchange employeeExchange() {
        return new DirectExchange(EXCHANGE);
    }

    // Connect exchange and queue using routing key
    @Bean
    public Binding notificationBinding(
            Queue notificationQueue,
            DirectExchange employeeExchange) {

        return BindingBuilder
                .bind(notificationQueue)
                .to(employeeExchange)
                .with(ROUTING_KEY);
    }

    // Holds messages that still fail after all retries
    @Bean
    public Queue notificationDeadLetterQueue() {
        return new Queue(DEAD_LETTER_QUEUE, true);
    }

    // Republishes via the default exchange instead of using queue arguments,
    // because arguments cannot be changed on an existing notification.queue
    @Bean
    public MessageRecoverer notificationMessageRecoverer(
            AmqpTemplate amqpTemplate) {

        return new RepublishMessageRecoverer(
                amqpTemplate, "", DEAD_LETTER_QUEUE);
    }
}