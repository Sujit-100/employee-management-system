package com.ems.employee_management_system.entity;

public enum OnboardingStatus {
    // Waiting for payroll-service
    PAYROLL_PENDING,
    // Waiting for attendance-service
    ATTENDANCE_PENDING,
    // A step failed, waiting until the payroll is cancelled
    COMPENSATING,
    COMPLETED,
    FAILED
}
