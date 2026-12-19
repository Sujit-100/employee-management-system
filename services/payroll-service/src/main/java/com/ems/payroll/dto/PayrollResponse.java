
package com.ems.payroll.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PayrollResponse(
        Long id,
        Long employeeId,
        BigDecimal basicSalary,
        BigDecimal allowances,
        BigDecimal deductions,
        BigDecimal netSalary,
        LocalDate payPeriod
) {}
