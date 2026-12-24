package com.ems.employee_management_system.event;

public enum PayrollCommandType {
    CREATE,
    // Compensation: undoes CREATE
    CANCEL
}
