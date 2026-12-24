package com.ems.employee_management_system.dto;

import com.ems.employee_management_system.entity.OnboardingStatus;

import java.time.Instant;

public record OnboardingResponse(
        String onboardingId,
        Long employeeId,
        OnboardingStatus status,
        String failureReason,
        Instant startedAt,
        Instant updatedAt
) {
}
