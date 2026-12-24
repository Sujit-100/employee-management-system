package com.ems.employee_management_system.event;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PayrollCommand(
        String onboardingId,
        PayrollCommandType type,
        Long employeeId,
        BigDecimal basicSalary,
        LocalDate joiningDate
) {
}
