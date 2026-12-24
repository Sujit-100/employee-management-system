package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.dto.EmployeeResponse;
import com.ems.employee_management_system.entity.Employee;
import com.ems.employee_management_system.publisher.EmployeeEventPublisher;
import com.ems.employee_management_system.publisher.EmployeeStreamPublisher;
import com.ems.employee_management_system.repository.EmployeeRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ems_test",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.admin.auto-create=false"
})
@Transactional
class EmployeeServiceIntegrationTest {

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private EmployeeRepository employeeRepository;

    // No RabbitMQ broker is needed for this test
    @MockitoBean
    private EmployeeEventPublisher employeeEventPublisher;

    // No Kafka broker is needed for this test
    @MockitoBean
    private EmployeeStreamPublisher employeeStreamPublisher;

    @Test
    void shouldRejectDuplicateEmailFromDatabase() {

        // Arrange: Insert an employee into the actual test database
        Employee existingEmployee = new Employee();
        existingEmployee.setName("Rahul Sharma");
        existingEmployee.setEmail("rahul@gmail.com");
        existingEmployee.setSalary(45000.0);
        existingEmployee.setDepartment("IT");

        employeeRepository.saveAndFlush(existingEmployee);

        // Prepare another registration request with the same email
        EmployeeRequest request = new EmployeeRequest();
        request.setName("Amit Patil");
        request.setEmail("rahul@gmail.com");
        request.setSalary(50000.0);
        request.setDepartment("HR");

        // Act + Assert: Service should reject duplicate email
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> employeeService.addEmployee(request)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());

        // Verify that only one employee exists
        assertEquals(1, employeeRepository.count());
    }


    @Test
    void shouldCreateEmployeeAndSaveToDatabase() {

        // Arrange: Prepare a new employee
        EmployeeRequest request = new EmployeeRequest();

        request.setName("Amit Patil");
        request.setEmail("amit.integration@gmail.com");
        request.setSalary(50000.0);
        request.setDepartment("IT");

        // Act: Call actual service
        EmployeeResponse response = employeeService.addEmployee(request);

        // Assert: Verify returned response
        assertNotNull(response);
        assertEquals("Amit Patil", response.getName());
        assertEquals("amit.integration@gmail.com", response.getEmail());

        // Assert: Verify employee actually exists in database
        assertTrue(
                employeeRepository.existsByEmail("amit.integration@gmail.com")
        );
    }

}