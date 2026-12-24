
package com.ems.payroll.controller;

import com.ems.payroll.dto.PayrollRequest;
import com.ems.payroll.dto.PayrollResponse;
import com.ems.payroll.service.PayrollService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payroll")
@PreAuthorize("hasAnyRole('ADMIN', 'FINANCE')")
public class PayrollController {

    private final PayrollService payrollService;

    public PayrollController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    // Create Payroll
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PayrollResponse createPayroll(
            @Valid @RequestBody PayrollRequest request) {
        return payrollService.createPayroll(request);
    }

    // Get All Payrolls
    @GetMapping
    public List<PayrollResponse> getAllPayrolls() {
        return payrollService.getAllPayrolls();
    }

    // Get Payroll By ID
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @PostAuthorize("hasAnyRole('ADMIN', 'FINANCE') "
            + "or @currentUser.isEmployee(returnObject.employeeId())")
    public PayrollResponse getPayrollById(@PathVariable Long id) {
        return payrollService.getPayrollById(id);
    }

    // Get Payrolls By Employee ID
    @GetMapping("/employee/{employeeId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FINANCE') "
            + "or @currentUser.isEmployee(#employeeId)")
    public List<PayrollResponse> getPayrollsByEmployeeId(
            @PathVariable Long employeeId) {
        return payrollService.getPayrollsByEmployeeId(employeeId);
    }

    // Update Payroll
    @PutMapping("/{id}")
    public PayrollResponse updatePayroll(
            @PathVariable Long id,
            @Valid @RequestBody PayrollRequest request) {
        return payrollService.updatePayroll(id, request);
    }

    // Delete Payroll
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePayroll(@PathVariable Long id) {
        payrollService.deletePayroll(id);
    }
}
