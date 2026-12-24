package com.ems.employee_management_system.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public class OnboardingRequest extends EmployeeRequest {

    @NotNull(message = "Joining date is required")
    private LocalDate joiningDate;

    public LocalDate getJoiningDate() {
        return joiningDate;
    }

    public void setJoiningDate(LocalDate joiningDate) {
        this.joiningDate = joiningDate;
    }
}
