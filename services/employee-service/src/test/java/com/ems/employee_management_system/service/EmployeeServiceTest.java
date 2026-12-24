
package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.dto.EmployeeResponse;
import com.ems.employee_management_system.entity.Employee;
import com.ems.employee_management_system.entity.EmployeeStatus;
import com.ems.employee_management_system.event.EmployeeEventType;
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
    private OutboxService outboxService;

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

        verify(outboxService).saveEmployeeCreatedEvent(
                argThat(event -> event.eventId() != null
                        && event.name().equals("Rahul Sharma")
                        && event.email().equals("rahul@gmail.com")));

        verifyStreamEvent(EmployeeEventType.CREATED, "Rahul Sharma");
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
        verify(employeeRepository, never()).saveAndFlush(any(Employee.class));
        verifyNoInteractions(outboxService);
    }


    // TEST 4: Update is published to Kafka but sends no welcome message
    @Test
    void shouldPublishUpdatedEvent() {

        EmployeeRequest request = new EmployeeRequest();
        request.setName("Rahul S");
        request.setEmail("rahul@gmail.com");
        request.setSalary(50000.0);
        request.setDepartment("HR");

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(new Employee()));
        when(employeeRepository.saveAndFlush(any(Employee.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        employeeService.updateEmployee(1L, request);

        verifyStreamEvent(EmployeeEventType.UPDATED, "Rahul S");
        verify(outboxService, never()).saveEmployeeCreatedEvent(any());
    }


    // TEST 5: Delete is published to Kafka
    @Test
    void shouldPublishDeletedEvent() {

        Employee employee = new Employee();
        employee.setName("Rahul Sharma");

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(employee));

        employeeService.deleteEmployee(1L);

        verify(employeeRepository).delete(employee);
        verifyStreamEvent(EmployeeEventType.DELETED, "Rahul Sharma");
    }


    // TEST 6: The onboarding must finish before anything else changes
    @Test
    void shouldNotChangePendingEmployee() {

        Employee employee = new Employee();
        employee.setStatus(EmployeeStatus.PENDING);

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(employee));

        assertEquals(HttpStatus.CONFLICT, assertThrows(
                ResponseStatusException.class,
                () -> employeeService.updateEmployee(1L, new EmployeeRequest())
        ).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(
                ResponseStatusException.class,
                () -> employeeService.deleteEmployee(1L)
        ).getStatusCode());

        verifyNoInteractions(outboxService);
    }

    private void verifyStreamEvent(EmployeeEventType type, String name) {

        verify(outboxService).saveEmployeeChangedEvent(
                argThat(event -> event.eventType() == type
                        && name.equals(event.name())
                        && event.eventId() != null
                        && event.occurredAt() != null));
    }
}
