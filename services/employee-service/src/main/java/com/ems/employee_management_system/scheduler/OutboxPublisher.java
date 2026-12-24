package com.ems.employee_management_system.scheduler;

import com.ems.employee_management_system.config.KafkaConfig;
import com.ems.employee_management_system.entity.OutboxDestination;
import com.ems.employee_management_system.entity.OutboxEvent;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;
import com.ems.employee_management_system.publisher.EmployeeStreamPublisher;
import com.ems.employee_management_system.repository.OutboxEventRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
@ConditionalOnProperty(
        name = "outbox.publisher.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class OutboxPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisher.class);

    private static final long MAX_RETRY_SECONDS = 30;

    private final OutboxEventRepository outboxEventRepository;
    private final EmployeeEventPublisher employeeEventPublisher;
    private final EmployeeStreamPublisher employeeStreamPublisher;

    public OutboxPublisher(
            OutboxEventRepository outboxEventRepository,
            EmployeeEventPublisher employeeEventPublisher,
            EmployeeStreamPublisher employeeStreamPublisher) {

        this.outboxEventRepository = outboxEventRepository;
        this.employeeEventPublisher = employeeEventPublisher;
        this.employeeStreamPublisher = employeeStreamPublisher;
    }

    // Separate jobs, so an outage of one broker does not delay the other
    @Scheduled(fixedDelayString = "${outbox.publisher.interval-ms:1000}")
    public void publishRabbitMQEvents() {
        publishPending(OutboxDestination.RABBITMQ);
    }

    @Scheduled(fixedDelayString = "${outbox.publisher.interval-ms:1000}")
    public void publishKafkaEvents() {
        publishPending(OutboxDestination.KAFKA);
    }

    // Sent events are kept for 7 days to help with troubleshooting
    @Scheduled(cron = "0 0 3 * * *")
    public void deleteOldEvents() {

        int deleted = outboxEventRepository.deletePublishedBefore(
                Instant.now().minus(Duration.ofDays(7)));

        log.info("Deleted {} old outbox events", deleted);
    }

    private void publishPending(OutboxDestination destination) {

        for (OutboxEvent event : outboxEventRepository
                .findTop100ByDestinationAndPublishedAtIsNullOrderById(
                        destination)) {

            // Stop at the first event that cannot be sent. Skipping it
            // would send later events first and break the order.
            if (isWaitingForRetry(event) || !publish(event)) {
                return;
            }
        }
    }

    private boolean isWaitingForRetry(OutboxEvent event) {
        return event.getNextAttemptAt() != null
                && event.getNextAttemptAt().isAfter(Instant.now());
    }

    private boolean publish(OutboxEvent event) {

        event.setAttempts(event.getAttempts() + 1);

        try {
            // Returns only after the broker has confirmed the event
            switch (event.getDestination()) {
                case RABBITMQ -> employeeEventPublisher.publish(
                        event.getEventId(), event.getPayload());
                case KAFKA -> employeeStreamPublisher.publish(
                        event.getTopic() != null
                                ? event.getTopic()
                                : KafkaConfig.EMPLOYEE_EVENTS_TOPIC,
                        event.getEmployeeId(), event.getPayload());
            }
        } catch (RuntimeException ex) {
            scheduleRetry(event, ex);
            return false;
        }

        // A crash right here sends the event again after the restart.
        // The consumers recognise it and ignore it.
        event.setPublishedAt(Instant.now());
        event.setNextAttemptAt(null);
        event.setLastError(null);
        outboxEventRepository.save(event);

        log.info("Published {} event {} for employee {}",
                event.getDestination(), event.getEventId(),
                event.getEmployeeId());
        return true;
    }

    // Waits 1, 2, 4, 8, 16 and then always 30 seconds. Never gives up.
    private void scheduleRetry(OutboxEvent event, RuntimeException ex) {

        long delay = Math.min(
                1L << Math.min(event.getAttempts() - 1, 10),
                MAX_RETRY_SECONDS);

        String error = String.valueOf(ex.getMessage());

        event.setNextAttemptAt(Instant.now().plusSeconds(delay));
        event.setLastError(error.substring(0, Math.min(error.length(), 500)));
        outboxEventRepository.save(event);

        log.warn("Could not publish {} event {} (attempt {}), "
                        + "next try in {}s: {}",
                event.getDestination(), event.getEventId(),
                event.getAttempts(), delay, error);
    }
}
