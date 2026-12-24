package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.dto.EmployeeResponse;
import com.ems.employee_management_system.entity.Employee;
import com.ems.employee_management_system.entity.EmployeeStatus;
import com.ems.employee_management_system.repository.EmployeeRepository;

import com.ems.employee_management_system.event.EmployeeChangedEvent;
import com.ems.employee_management_system.event.EmployeeCreatedEvent;
import com.ems.employee_management_system.event.EmployeeEventType;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    // Saves events, which OutboxPublisher sends in the background
    private final OutboxService outboxService;

    public EmployeeService(
            EmployeeRepository employeeRepository,
            OutboxService outboxService) {

        this.employeeRepository = employeeRepository;
        this.outboxService = outboxService;
    }

    // Tell other services about an employee change through Kafka
    private void saveChangedEvent(EmployeeEventType type, Employee employee) {

        outboxService.saveEmployeeChangedEvent(
                new EmployeeChangedEvent(
                        UUID.randomUUID().toString(),
                        type,
                        employee.getId(),
                        employee.getName(),
                        employee.getDepartment(),
                        Instant.now().truncatedTo(ChronoUnit.MILLIS)
                )
        );
    }

    // Convert Employee Entity into EmployeeResponse DTO
    private EmployeeResponse mapToResponse(Employee employee) {

        return new EmployeeResponse(
                employee.getId(),
                employee.getName(),
                employee.getEmail(),
                employee.getSalary(),
                employee.getDepartment(),
                employee.getStatus()
        );
    }

    // Used for a new employee and for a completed onboarding
    @Transactional
    public void saveCreatedEvents(Employee employee) {

        // Welcome notification through RabbitMQ
        outboxService.saveEmployeeCreatedEvent(new EmployeeCreatedEvent(
                UUID.randomUUID().toString(),
                employee.getId(),
                employee.getName(),
                employee.getEmail()
        ));

        // Employee stream through Kafka
        saveChangedEvent(EmployeeEventType.CREATED, employee);
    }

    // CREATE: the employee and its events are saved together or not at all
    @Transactional
    public EmployeeResponse addEmployee(EmployeeRequest request) {

        // Step 1: Check whether email already exists
        if (employeeRepository.existsByEmail(request.getEmail())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Employee email already exists"
            );
        }

        // Step 2: Convert DTO into Entity
        Employee employee = new Employee();

        employee.setName(request.getName());
        employee.setEmail(request.getEmail());
        employee.setSalary(request.getSalary());
        employee.setDepartment(request.getDepartment());
        employee.setStatus(EmployeeStatus.ACTIVE);

        // Step 3: Save employee
        Employee savedEmployee = employeeRepository.save(employee);

        // Step 4: Save events for RabbitMQ and Kafka
        saveCreatedEvents(savedEmployee);

        // Step 5: Convert Entity into Response DTO
        return mapToResponse(savedEmployee);
    }

    // READ ALL
    public List<EmployeeResponse> getAllEmployees() {

        return employeeRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // READ BY ID
    public EmployeeResponse getEmployeeById(Long id) {

        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Employee not found with id: " + id
                        )
                );

        return mapToResponse(employee);
    }

    // UPDATE
    @Transactional
    public EmployeeResponse updateEmployee(
            Long id, EmployeeRequest request) {

        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Employee not found with id: " + id
                        )
                );

        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Employee is not active"
            );
        }

        // Reject an email that belongs to a different employee
        if (employeeRepository.existsByEmailAndIdNot(
                request.getEmail(), id)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Employee email already exists"
            );
        }

        employee.setName(request.getName());
        employee.setEmail(request.getEmail());
        employee.setSalary(request.getSalary());
        employee.setDepartment(request.getDepartment());

        // Flush locks the row first, so simultaneous updates of one
        // employee save their events in the same order
        Employee updatedEmployee =
                employeeRepository.saveAndFlush(employee);

        saveChangedEvent(EmployeeEventType.UPDATED, updatedEmployee);

        return mapToResponse(updatedEmployee);
    }

    // DELETE
    @Transactional
    public void deleteEmployee(Long id) {

        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Employee not found with id: " + id
                        )
                );

        if (employee.getStatus() == EmployeeStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Employee onboarding is still running"
            );
        }

        employeeRepository.delete(employee);
        employeeRepository.flush();

        saveChangedEvent(EmployeeEventType.DELETED, employee);
    }
}