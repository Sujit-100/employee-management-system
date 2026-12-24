package com.ems.payroll.event;

public record OnboardingReply(
        String onboardingId,
        OnboardingReplyType type,
        // Only filled when a step was rejected
        String reason
) {
}
