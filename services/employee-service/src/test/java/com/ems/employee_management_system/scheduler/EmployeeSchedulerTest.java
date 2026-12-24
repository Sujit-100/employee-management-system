package com.ems.employee_management_system.scheduler;

import com.ems.employee_management_system.dto.EmployeeResponse;
import com.ems.employee_management_system.entity.EmployeeStatus;
import com.ems.employee_management_system.service.EmployeeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class EmployeeSchedulerTest {

    @Test
    void shouldReportCountWithoutPrivateData(CapturedOutput output) {

        EmployeeService employeeService = mock(EmployeeService.class);
        when(employeeService.getAllEmployees()).thenReturn(List.of(
                new EmployeeResponse(7L, "Asha", "asha@example.com",
                        54321.0, "IT", EmployeeStatus.ACTIVE)));

        new EmployeeScheduler(employeeService).generateEmployeeReport();

        assertTrue(output.getOut().contains("Total Employees: 1"));
        assertFalse(output.getOut().contains("Asha"));
        assertFalse(output.getOut().contains("asha@example.com"));
        assertFalse(output.getOut().contains("54321"));
    }
}
