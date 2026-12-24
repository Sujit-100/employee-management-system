package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.dto.EmployeeResponse;
import com.ems.employee_management_system.entity.Employee;
import com.ems.employee_management_system.repository.EmployeeRepository;

// NEW: RabbitMQ imports
import com.ems.employee_management_system.event.EmployeeCreatedEvent;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;

// Kafka imports
import com.ems.employee_management_system.event.EmployeeChangedEvent;
import com.ems.employee_management_system.event.EmployeeEventType;
import com.ems.employee_management_system.publisher.EmployeeStreamPublisher;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    // NEW: Event Publisher
    private final EmployeeEventPublisher employeeEventPublisher;

    // Kafka event stream
    private final EmployeeStreamPublisher employeeStreamPublisher;

    // UPDATED: Constructor Injection
    public EmployeeService(
            EmployeeRepository employeeRepository,
            EmployeeEventPublisher employeeEventPublisher,
            EmployeeStreamPublisher employeeStreamPublisher) {

        this.employeeRepository = employeeRepository;
        this.employeeEventPublisher = employeeEventPublisher;
        this.employeeStreamPublisher = employeeStreamPublisher;
    }

    // Tell other services about an employee change through Kafka
    private void publishChange(EmployeeEventType type, Employee employee) {

        employeeStreamPublisher.publishEmployeeChangedEvent(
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
                employee.getDepartment()
        );
    }

    // CREATE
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

        // Step 3: Save employee
        Employee savedEmployee = employeeRepository.save(employee);

        // NEW: Step 4: Create EmployeeCreatedEvent
        EmployeeCreatedEvent event = new EmployeeCreatedEvent(
                savedEmployee.getId(),
                savedEmployee.getName(),
                savedEmployee.getEmail()
        );

        // NEW: Step 5: Publish event to RabbitMQ
        employeeEventPublisher.publishEmployeeCreatedEvent(event);

        // Step 6: Publish change to the Kafka stream
        publishChange(EmployeeEventType.CREATED, savedEmployee);

        // Step 7: Convert Entity into Response DTO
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
    public EmployeeResponse updateEmployee(
            Long id, EmployeeRequest request) {

        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Employee not found with id: " + id
                        )
                );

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

        Employee updatedEmployee = employeeRepository.save(employee);

        publishChange(EmployeeEventType.UPDATED, updatedEmployee);

        return mapToResponse(updatedEmployee);
    }

    // DELETE
    public void deleteEmployee(Long id) {

        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Employee not found with id: " + id
                        )
                );

        employeeRepository.delete(employee);

        publishChange(EmployeeEventType.DELETED, employee);
    }
}