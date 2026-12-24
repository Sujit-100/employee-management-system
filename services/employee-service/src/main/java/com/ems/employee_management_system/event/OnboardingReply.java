package com.ems.employee_management_system.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record OnboardingReply(
        @NotBlank String onboardingId,
        @NotNull OnboardingReplyType type,
        // Only filled when a step was rejected
        String reason
) {
}
