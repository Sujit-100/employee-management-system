package com.ems.attendance.entity;

import jakarta.persistence.*;
import java.time.Instant;

// Local copy of an employee, kept up to date by Kafka events
@Entity
@Table(name = "employee_snapshot")
public class EmployeeSnapshot {

    // Same ID as in employee-service, so it is not generated here
    @Id
    private Long employeeId;

    @Column(nullable = false)
    private String name;

    private String department;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private Instant lastEventAt;

    public EmployeeSnapshot() {
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getLastEventAt() {
        return lastEventAt;
    }

    public void setLastEventAt(Instant lastEventAt) {
        this.lastEventAt = lastEventAt;
    }
}
