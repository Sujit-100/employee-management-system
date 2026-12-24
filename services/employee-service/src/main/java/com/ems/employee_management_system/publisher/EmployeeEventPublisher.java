package com.ems.employee_management_system.publisher;

import com.ems.employee_management_system.config.RabbitMQConfig;
import com.ems.employee_management_system.event.EmployeeCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class EmployeeEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public EmployeeEventPublisher(
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper) {

        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishEmployeeCreatedEvent(
            EmployeeCreatedEvent event) {

        // Convert event into JSON
        String message = objectMapper.writeValueAsString(event);

        // The employee is already saved at this point, so a broker outage
        // must not fail the request. The event itself is lost in that case.
        try {
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.EXCHANGE,
                    RabbitMQConfig.ROUTING_KEY,
                    message
            );

            log.info("Employee created event published for employee {}",
                    event.employeeId());
        } catch (AmqpException ex) {
            log.error("Employee created event NOT published for employee {}",
                    event.employeeId(), ex);
        }
    }
}