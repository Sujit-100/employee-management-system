package com.ems.employee_management_system.service;

import com.ems.employee_management_system.dto.EmployeeRequest;
import com.ems.employee_management_system.dto.OnboardingRequest;
import com.ems.employee_management_system.dto.OnboardingResponse;
import com.ems.employee_management_system.entity.EmployeeStatus;
import com.ems.employee_management_system.entity.OnboardingStatus;
import com.ems.employee_management_system.entity.OutboxEvent;
import com.ems.employee_management_system.event.OnboardingReply;
import com.ems.employee_management_system.event.OnboardingReplyType;
import com.ems.employee_management_system.repository.EmployeeRepository;
import com.ems.employee_management_system.repository.OnboardingRepository;
import com.ems.employee_management_system.repository.OutboxEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Checks every step of the Saga with a real database but without brokers
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:employee_onboarding",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.listener.auto-startup=false",
        "outbox.publisher.enabled=false"
})
class OnboardingServiceTest {

    @Autowired
    private OnboardingService onboardingService;

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private OnboardingRepository onboardingRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void clean() {
        outboxEventRepository.deleteAll();
        onboardingRepository.deleteAll();
        employeeRepository.deleteAll();
    }

    @Test
    void shouldCompleteOnboarding() {

        OnboardingResponse started = start();
        assertState(started, OnboardingStatus.PAYROLL_PENDING,
                EmployeeStatus.PENDING);
        assertEquals(List.of("onboarding.payroll.commands"), topics());

        reply(started, OnboardingReplyType.PAYROLL_CREATED);
        assertState(started, OnboardingStatus.ATTENDANCE_PENDING,
                EmployeeStatus.PENDING);

        reply(started, OnboardingReplyType.ATTENDANCE_REGISTERED);
        assertState(started, OnboardingStatus.COMPLETED,
                EmployeeStatus.ACTIVE);

        // null is the RabbitMQ welcome event, sent only at the very end
        assertEquals(Arrays.asList(
                "onboarding.payroll.commands",
                "onboarding.attendance.commands",
                null,
                "employee.events"), topics());
    }

    @Test
    void shouldRejectEmployeeWhenPayrollIsRejected() {

        OnboardingResponse started = start();

        reply(started, OnboardingReplyType.PAYROLL_REJECTED);

        assertState(started, OnboardingStatus.FAILED, EmployeeStatus.REJECTED);
        assertEquals("reason", onboardingService
                .getOnboarding(started.onboardingId()).failureReason());

        // Nothing to undo and no welcome message
        assertEquals(List.of("onboarding.payroll.commands"), topics());
    }

    @Test
    void shouldCancelPayrollWhenAttendanceIsRejected() {

        OnboardingResponse started = start();

        reply(started, OnboardingReplyType.PAYROLL_CREATED);
        reply(started, OnboardingReplyType.ATTENDANCE_REJECTED);
        assertState(started, OnboardingStatus.COMPENSATING,
                EmployeeStatus.PENDING);
        assertEquals(List.of(
                "onboarding.payroll.commands",
                "onboarding.attendance.commands",
                "onboarding.payroll.commands"), topics());
        assertTrue(events().get(2).getPayload().contains("CANCEL"));

        reply(started, OnboardingReplyType.PAYROLL_CANCELLED);
        assertState(started, OnboardingStatus.FAILED, EmployeeStatus.REJECTED);
        assertEquals("reason", onboardingService
                .getOnboarding(started.onboardingId()).failureReason());
    }

    @Test
    void shouldIgnoreRepeatedAndUnknownReplies() {

        OnboardingResponse started = start();

        reply(started, OnboardingReplyType.PAYROLL_CREATED);
        reply(started, OnboardingReplyType.PAYROLL_CREATED);
        reply(started, OnboardingReplyType.ATTENDANCE_REGISTERED);
        reply(started, OnboardingReplyType.ATTENDANCE_REGISTERED);
        reply(started, OnboardingReplyType.ATTENDANCE_REJECTED);
        onboardingService.handleReply(new OnboardingReply(
                "unknown", OnboardingReplyType.PAYROLL_CREATED, null));

        assertState(started, OnboardingStatus.COMPLETED,
                EmployeeStatus.ACTIVE);
        assertEquals(4, outboxEventRepository.count());
    }

    @Test
    void shouldAllowSameEmailAgainOnlyAfterRejection() {

        OnboardingResponse first = start();

        assertEquals(HttpStatus.CONFLICT, assertThrows(
                ResponseStatusException.class, this::start).getStatusCode());

        reply(first, OnboardingReplyType.PAYROLL_REJECTED);

        assertNotEquals(first.employeeId(), start().employeeId());
    }

    @Test
    void shouldKeepNormalCreationUnchanged() {

        EmployeeRequest request = new EmployeeRequest();
        fill(request);

        assertEquals(EmployeeStatus.ACTIVE,
                employeeService.addEmployee(request).getStatus());
        assertEquals(0, onboardingRepository.count());
        assertEquals(2, outboxEventRepository.count());
    }

    private OnboardingResponse start() {

        OnboardingRequest request = new OnboardingRequest();
        fill(request);
        request.setJoiningDate(LocalDate.parse("2027-01-04"));
        return onboardingService.startOnboarding(request);
    }

    private void fill(EmployeeRequest request) {
        request.setName("Asha");
        request.setEmail("asha@example.com");
        request.setSalary(100.0);
        request.setDepartment("IT");
    }

    private void reply(OnboardingResponse started, OnboardingReplyType type) {
        onboardingService.handleReply(new OnboardingReply(
                started.onboardingId(), type, "reason"));
    }

    private void assertState(OnboardingResponse started,
                             OnboardingStatus status, EmployeeStatus employee) {

        assertEquals(status, onboardingService
                .getOnboarding(started.onboardingId()).status());
        assertEquals(employee, employeeService
                .getEmployeeById(started.employeeId()).getStatus());
    }

    private List<OutboxEvent> events() {
        return outboxEventRepository.findAll(
                Sort.by("id"));
    }

    private List<String> topics() {
        return events().stream().map(OutboxEvent::getTopic).toList();
    }
}
