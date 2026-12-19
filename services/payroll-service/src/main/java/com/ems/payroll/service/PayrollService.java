
package com.ems.payroll.service;

import com.ems.payroll.dto.PayrollRequest;
import com.ems.payroll.dto.PayrollResponse;
import com.ems.payroll.entity.Payroll;
import com.ems.payroll.repository.PayrollRepository;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PayrollService {

    private final PayrollRepository payrollRepository;

    public PayrollService(PayrollRepository payrollRepository) {
        this.payrollRepository = payrollRepository;
    }

    // CREATE
    public PayrollResponse createPayroll(PayrollRequest request) {

        Payroll payroll = new Payroll();

        payroll.setEmployeeId(request.employeeId());
        payroll.setBasicSalary(request.basicSalary());
        payroll.setAllowances(request.allowances());
        payroll.setDeductions(request.deductions());
        payroll.setPayPeriod(request.payPeriod());

        Payroll savedPayroll = payrollRepository.save(payroll);

        return toResponse(savedPayroll);
    }

    // GET ALL
    public List<PayrollResponse> getAllPayrolls() {
        return payrollRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // GET BY ID
    public PayrollResponse getPayrollById(Long id) {

        Payroll payroll = payrollRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Payroll not found with id: " + id));

        return toResponse(payroll);
    }

    // GET BY EMPLOYEE ID
    public List<PayrollResponse> getPayrollsByEmployeeId(Long employeeId) {
        return payrollRepository.findByEmployeeId(employeeId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // UPDATE
    public PayrollResponse updatePayroll(Long id, PayrollRequest request) {

        Payroll payroll = payrollRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Payroll not found with id: " + id));

        payroll.setBasicSalary(request.basicSalary());
        payroll.setAllowances(request.allowances());
        payroll.setDeductions(request.deductions());
        payroll.setPayPeriod(request.payPeriod());

        Payroll updatedPayroll = payrollRepository.save(payroll);

        return toResponse(updatedPayroll);
    }

    // DELETE
    public void deletePayroll(Long id) {

        Payroll payroll = payrollRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Payroll not found with id: " + id));

        payrollRepository.delete(payroll);
    }

    // ENTITY TO RESPONSE DTO
    private PayrollResponse toResponse(Payroll payroll) {

        return new PayrollResponse(
                payroll.getId(),
                payroll.getEmployeeId(),
                payroll.getBasicSalary(),
                payroll.getAllowances(),
                payroll.getDeductions(),
                payroll.getNetSalary(),
                payroll.getPayPeriod()
        );
    }
}
