package com.ems.attendance.consumer;

import com.ems.attendance.config.KafkaConfig;
import com.ems.attendance.event.AttendanceCommand;
import com.ems.attendance.event.OnboardingReply;
import com.ems.attendance.publisher.OnboardingReplyPublisher;
import com.ems.attendance.service.OnboardingAttendanceService;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.util.Set;

@Component
public class AttendanceCommandConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(AttendanceCommandConsumer.class);

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final OnboardingAttendanceService onboardingAttendanceService;
    private final OnboardingReplyPublisher onboardingReplyPublisher;

    public AttendanceCommandConsumer(
            ObjectMapper objectMapper,
            Validator validator,
            OnboardingAttendanceService onboardingAttendanceService,
            OnboardingReplyPublisher onboardingReplyPublisher) {

        this.objectMapper = objectMapper;
        this.validator = validator;
        this.onboardingAttendanceService = onboardingAttendanceService;
        this.onboardingReplyPublisher = onboardingReplyPublisher;
    }

    // Kafka keeps the command until this method has finished, so neither
    // the command nor the reply gets lost
    @KafkaListener(topics = KafkaConfig.ATTENDANCE_COMMANDS_TOPIC)
    public void consumeCommand(String message) {

        AttendanceCommand command =
                objectMapper.readValue(message, AttendanceCommand.class);

        Set<ConstraintViolation<AttendanceCommand>> violations =
                validator.validate(command);

        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(
                    "Invalid attendance command", violations);
        }

        OnboardingReply reply = onboardingAttendanceService.handle(command);

        onboardingReplyPublisher.publish(command.employeeId(), reply);

        log.info("Answered onboarding {} with {}",
                command.onboardingId(), reply.type());
    }
}
