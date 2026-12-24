package com.ems.employee_management_system.event;

import java.time.Instant;
import java.time.LocalDate;

public record AttendanceCommand(
        String onboardingId,
        Long employeeId,
        String name,
        String department,
        LocalDate joiningDate,
        Instant occurredAt
) {
}
