package com.ems.employee_management_system.scheduler;

import com.ems.employee_management_system.service.EmployeeService;
import com.ems.employee_management_system.dto.EmployeeResponse;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class EmployeeScheduler {

    private final EmployeeService employeeService;

    // Constructor injection
    public EmployeeScheduler(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    // Runs every minute for testing
    @Scheduled(cron = "0 * * * * *")
    public void generateEmployeeReport() {

        System.out.println("========== EMPLOYEE REPORT ==========");

        // Fetch all employees from database through service
        List<EmployeeResponse> employees =
                employeeService.getAllEmployees();

        // Display only the count: names, emails and salaries are private
        // and do not belong in a log
        System.out.println("Total Employees: " + employees.size());

        System.out.println("=====================================");
    }
}