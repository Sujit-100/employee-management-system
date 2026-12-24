package com.ems.employee_management_system.consumer;

import com.ems.employee_management_system.config.KafkaConfig;
import com.ems.employee_management_system.event.OnboardingReply;
import com.ems.employee_management_system.service.OnboardingService;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.util.Set;

@Component
public class OnboardingReplyConsumer {

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final OnboardingService onboardingService;

    public OnboardingReplyConsumer(
            ObjectMapper objectMapper,
            Validator validator,
            OnboardingService onboardingService) {

        this.objectMapper = objectMapper;
        this.validator = validator;
        this.onboardingService = onboardingService;
    }

    @KafkaListener(topics = KafkaConfig.REPLIES_TOPIC)
    public void consumeReply(String message) {

        OnboardingReply reply =
                objectMapper.readValue(message, OnboardingReply.class);

        Set<ConstraintViolation<OnboardingReply>> violations =
                validator.validate(reply);

        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(
                    "Invalid onboarding reply", violations);
        }

        onboardingService.handleReply(reply);
    }
}
