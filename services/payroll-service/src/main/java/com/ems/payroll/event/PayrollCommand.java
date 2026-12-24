package com.ems.payroll.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PayrollCommand(
        @NotBlank String onboardingId,
        @NotNull PayrollCommandType type,
        @NotNull Long employeeId,
        @NotNull BigDecimal basicSalary,
        @NotNull LocalDate joiningDate
) {
}
