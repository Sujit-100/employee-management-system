
package com.ems.payroll.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PayrollRequest(

        @NotNull
        @Positive
        Long employeeId,

        @NotNull
        @PositiveOrZero
        BigDecimal basicSalary,

        @NotNull
        @PositiveOrZero
        BigDecimal allowances,

        @NotNull
        @PositiveOrZero
        BigDecimal deductions,

        @NotNull
        LocalDate payPeriod

) {}
