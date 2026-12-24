
package com.ems.employee_management_system.dto;

import com.ems.employee_management_system.entity.EmployeeStatus;

public class EmployeeResponse {

    private Long id;
    private String name;
    private String email;
    private Double salary;
    private String department;
    private EmployeeStatus status;

    public EmployeeResponse() {
    }

    public EmployeeResponse(Long id, String name, String email,
                            Double salary, String department,
                            EmployeeStatus status) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.salary = salary;
        this.department = department;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Double getSalary() {
        return salary;
    }

    public void setSalary(Double salary) {
        this.salary = salary;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public EmployeeStatus getStatus() {
        return status;
    }

    public void setStatus(EmployeeStatus status) {
        this.status = status;
    }
}
