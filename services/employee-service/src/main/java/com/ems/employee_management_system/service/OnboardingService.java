package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.OnboardingRequest;
import com.ems.employee_management_system.dto.OnboardingResponse;
import com.ems.employee_management_system.entity.Employee;
import com.ems.employee_management_system.entity.EmployeeStatus;
import com.ems.employee_management_system.entity.Onboarding;
import com.ems.employee_management_system.entity.OnboardingStatus;
import com.ems.employee_management_system.event.AttendanceCommand;
import com.ems.employee_management_system.event.OnboardingReply;
import com.ems.employee_management_system.event.PayrollCommand;
import com.ems.employee_management_system.event.PayrollCommandType;
import com.ems.employee_management_system.repository.EmployeeRepository;
import com.ems.employee_management_system.repository.OnboardingRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

// Saga orchestrator: decides the next step and what to undo after a failure.
// Every step saves the new state and the next command in one transaction.
@Service
public class OnboardingService {

    private static final Logger log =
            LoggerFactory.getLogger(OnboardingService.class);

    private final OnboardingRepository onboardingRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;
    private final OutboxService outboxService;

    public OnboardingService(
            OnboardingRepository onboardingRepository,
            EmployeeRepository employeeRepository,
            EmployeeService employeeService,
            OutboxService outboxService) {

        this.onboardingRepository = onboardingRepository;
        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
        this.outboxService = outboxService;
    }

    // Step 1: Save a pending employee and ask payroll-service
    @Transactional
    public OnboardingResponse startOnboarding(OnboardingRequest request) {

        if (employeeRepository.existsByEmail(request.getEmail())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Employee email already exists"
            );
        }

        Employee employee = new Employee();

        employee.setName(request.getName());
        employee.setEmail(request.getEmail());
        employee.setSalary(request.getSalary());
        employee.setDepartment(request.getDepartment());
        employee.setStatus(EmployeeStatus.PENDING);

        Employee savedEmployee = employeeRepository.save(employee);

        Onboarding onboarding = new Onboarding();

        onboarding.setId(UUID.randomUUID().toString());
        onboarding.setEmployeeId(savedEmployee.getId());
        onboarding.setJoiningDate(request.getJoiningDate());
        onboarding.setStartedAt(Instant.now());

        changeStatus(onboarding, OnboardingStatus.PAYROLL_PENDING);
        savePayrollCommand(PayrollCommandType.CREATE, onboarding, savedEmployee);

        return toResponse(onboarding);
    }

    @Transactional(readOnly = true)
    public OnboardingResponse getOnboarding(String onboardingId) {

        return onboardingRepository.findById(onboardingId)
                .map(this::toResponse)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Onboarding not found with id: " + onboardingId
                        )
                );
    }

    // Steps 2 and 3: Continue, finish or undo, depending on the reply
    @Transactional
    public void handleReply(OnboardingReply reply) {

        Onboarding onboarding = onboardingRepository
                .findById(reply.onboardingId())
                .orElse(null);

        // Kafka can deliver a reply twice. The second one no longer fits
        // the current status and is ignored.
        if (onboarding == null || !isExpected(onboarding, reply)) {
            log.info("Ignored {} for onboarding {}",
                    reply.type(), reply.onboardingId());
            return;
        }

        Employee employee = employeeRepository
                .findById(onboarding.getEmployeeId())
                .orElseThrow();

        switch (reply.type()) {

            case PAYROLL_CREATED -> {
                changeStatus(onboarding, OnboardingStatus.ATTENDANCE_PENDING);
                saveAttendanceCommand(onboarding, employee);
            }

            // Last step succeeded: only now is the employee announced
            case ATTENDANCE_REGISTERED -> {
                employee.setStatus(EmployeeStatus.ACTIVE);
                employeeRepository.saveAndFlush(employee);
                employeeService.saveCreatedEvents(employee);
                changeStatus(onboarding, OnboardingStatus.COMPLETED);
            }

            // Nothing was created elsewhere, so there is nothing to undo
            case PAYROLL_REJECTED -> {
                onboarding.setFailureReason(reply.reason());
                rejectEmployee(onboarding, employee);
            }

            // The payroll already exists and has to be removed first
            case ATTENDANCE_REJECTED -> {
                onboarding.setFailureReason(reply.reason());
                changeStatus(onboarding, OnboardingStatus.COMPENSATING);
                savePayrollCommand(
                        PayrollCommandType.CANCEL, onboarding, employee);
            }

            case PAYROLL_CANCELLED -> rejectEmployee(onboarding, employee);
        }
    }

    private boolean isExpected(Onboarding onboarding, OnboardingReply reply) {

        OnboardingStatus expected = switch (reply.type()) {
            case PAYROLL_CREATED, PAYROLL_REJECTED ->
                    OnboardingStatus.PAYROLL_PENDING;
            case ATTENDANCE_REGISTERED, ATTENDANCE_REJECTED ->
                    OnboardingStatus.ATTENDANCE_PENDING;
            case PAYROLL_CANCELLED -> OnboardingStatus.COMPENSATING;
        };

        return onboarding.getStatus() == expected;
    }

    private void rejectEmployee(Onboarding onboarding, Employee employee) {
        employee.setStatus(EmployeeStatus.REJECTED);
        employeeRepository.save(employee);
        changeStatus(onboarding, OnboardingStatus.FAILED);
    }

    private void changeStatus(Onboarding onboarding, OnboardingStatus status) {

        onboarding.setStatus(status);
        onboarding.setUpdatedAt(Instant.now());
        onboardingRepository.save(onboarding);

        log.info("Onboarding {} of employee {} is now {}",
                onboarding.getId(), onboarding.getEmployeeId(), status);
    }

    private void savePayrollCommand(
            PayrollCommandType type, Onboarding onboarding, Employee employee) {

        outboxService.savePayrollCommand(new PayrollCommand(
                onboarding.getId(),
                type,
                employee.getId(),
                BigDecimal.valueOf(employee.getSalary()),
                onboarding.getJoiningDate()
        ));
    }

    private void saveAttendanceCommand(
            Onboarding onboarding, Employee employee) {

        outboxService.saveAttendanceCommand(new AttendanceCommand(
                onboarding.getId(),
                employee.getId(),
                employee.getName(),
                employee.getDepartment(),
                onboarding.getJoiningDate(),
                Instant.now().truncatedTo(ChronoUnit.MILLIS)
        ));
    }

    private OnboardingResponse toResponse(Onboarding onboarding) {
        return new OnboardingResponse(
                onboarding.getId(),
                onboarding.getEmployeeId(),
                onboarding.getStatus(),
                onboarding.getFailureReason(),
                onboarding.getStartedAt(),
                onboarding.getUpdatedAt()
        );
    }
}
