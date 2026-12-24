
package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.dto.EmployeeResponse;
import com.ems.employee_management_system.entity.Employee;
import com.ems.employee_management_system.event.EmployeeCreatedEvent;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;
import com.ems.employee_management_system.repository.EmployeeRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;

import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private EmployeeEventPublisher employeeEventPublisher;

    @InjectMocks
    private EmployeeService employeeService;


    // TEST 1: Successful employee registration
    @Test
    void shouldCreateEmployee() {

        // ARRANGE: Prepare test data

        EmployeeRequest request = new EmployeeRequest();

        request.setName("Rahul Sharma");
        request.setEmail("rahul@gmail.com");
        request.setSalary(45000.0);
        request.setDepartment("IT");

        when(employeeRepository.existsByEmail("rahul@gmail.com"))
                .thenReturn(false);

        when(employeeRepository.save(any(Employee.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));


        // ACT: Execute the actual method

        EmployeeResponse response = employeeService.addEmployee(request);


        // ASSERT: Verify expected output

        assertNotNull(response);

        assertEquals("Rahul Sharma", response.getName());
        assertEquals("rahul@gmail.com", response.getEmail());
        assertEquals(45000.0, response.getSalary());
        assertEquals("IT", response.getDepartment());


        // VERIFY: Check repository interactions

        verify(employeeRepository).existsByEmail("rahul@gmail.com");

        verify(employeeRepository).save(any(Employee.class));

        verify(employeeEventPublisher).publishEmployeeCreatedEvent(
                new EmployeeCreatedEvent(
                        null, "Rahul Sharma", "rahul@gmail.com"));
    }


    // TEST 2: Reject duplicate email
    @Test
    void shouldRejectDuplicateEmail() {

        // ARRANGE

        EmployeeRequest request = new EmployeeRequest();

        request.setName("Rahul Sharma");
        request.setEmail("rahul@gmail.com");
        request.setSalary(45000.0);
        request.setDepartment("IT");

        when(employeeRepository.existsByEmail("rahul@gmail.com"))
                .thenReturn(true);


        // ACT + ASSERT

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> employeeService.addEmployee(request)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());


        // VERIFY: Employee should not be saved

        verify(employeeRepository, never()).save(any(Employee.class));
    }


    // TEST 3: Reject an update that takes another employee's email
    @Test
    void shouldRejectUpdateToAnotherEmployeesEmail() {

        EmployeeRequest request = new EmployeeRequest();
        request.setName("Rahul Sharma");
        request.setEmail("taken@gmail.com");
        request.setSalary(45000.0);
        request.setDepartment("IT");

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(new Employee()));
        when(employeeRepository.existsByEmailAndIdNot("taken@gmail.com", 1L))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> employeeService.updateEmployee(1L, request)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(employeeRepository, never()).save(any(Employee.class));
    }
}
