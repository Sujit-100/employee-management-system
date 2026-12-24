package com.ems.attendance.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;

public record AttendanceCommand(
        @NotBlank String onboardingId,
        @NotNull Long employeeId,
        @NotBlank String name,
        String department,
        @NotNull LocalDate joiningDate,
        @NotNull Instant occurredAt
) {
}
