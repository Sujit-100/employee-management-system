package com.ems.payroll.event;

public enum PayrollCommandType {
    CREATE,
    // Compensation: undoes CREATE
    CANCEL
}
