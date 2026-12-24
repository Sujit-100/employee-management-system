package com.ems.payroll.consumer;

import com.ems.payroll.config.KafkaConfig;
import com.ems.payroll.event.OnboardingReply;
import com.ems.payroll.event.PayrollCommand;
import com.ems.payroll.publisher.OnboardingReplyPublisher;
import com.ems.payroll.service.OnboardingPayrollService;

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
public class PayrollCommandConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(PayrollCommandConsumer.class);

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final OnboardingPayrollService onboardingPayrollService;
    private final OnboardingReplyPublisher onboardingReplyPublisher;

    public PayrollCommandConsumer(
            ObjectMapper objectMapper,
            Validator validator,
            OnboardingPayrollService onboardingPayrollService,
            OnboardingReplyPublisher onboardingReplyPublisher) {

        this.objectMapper = objectMapper;
        this.validator = validator;
        this.onboardingPayrollService = onboardingPayrollService;
        this.onboardingReplyPublisher = onboardingReplyPublisher;
    }

    // Kafka keeps the command until this method has finished, so neither
    // the command nor the reply gets lost
    @KafkaListener(topics = KafkaConfig.PAYROLL_COMMANDS_TOPIC)
    public void consumeCommand(String message) {

        PayrollCommand command =
                objectMapper.readValue(message, PayrollCommand.class);

        Set<ConstraintViolation<PayrollCommand>> violations =
                validator.validate(command);

        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(
                    "Invalid payroll command", violations);
        }

        OnboardingReply reply = onboardingPayrollService.handle(command);

        onboardingReplyPublisher.publish(command.employeeId(), reply);

        log.info("Answered {} for onboarding {} with {}",
                command.type(), command.onboardingId(), reply.type());
    }
}
