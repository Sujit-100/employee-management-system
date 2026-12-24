package com.ems.employee_management_system.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE = "employee.exchange";

    public static final String QUEUE = "notification.queue";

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
}