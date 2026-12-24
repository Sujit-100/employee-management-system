
package com.ems.payroll.service;

import com.ems.payroll.dto.PayrollRequest;
import com.ems.payroll.dto.PayrollResponse;
import com.ems.payroll.entity.Payroll;
import com.ems.payroll.repository.PayrollRepository;

import com.ems.payroll.client.EmployeeClient;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClientException;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PayrollService {

    private final PayrollRepository payrollRepository;
    private final EmployeeClient employeeClient;

    public PayrollService(
            PayrollRepository payrollRepository,
            EmployeeClient employeeClient) {

        this.payrollRepository = payrollRepository;
        this.employeeClient = employeeClient;
    }
    // CREATE
    public PayrollResponse createPayroll(PayrollRequest request) {

        boolean exists;

        try {
            exists = employeeClient.employeeExists(
                    request.employeeId()
            );
        } catch (RestClientException | IllegalStateException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Employee Service is unavailable",
                    ex
            );
        }

        if (!exists) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Employee not found with ID: "
                            + request.employeeId()
            );
        }

        Payroll payroll = new Payroll();

        payroll.setEmployeeId(request.employeeId());
        payroll.setBasicSalary(request.basicSalary());
        payroll.setAllowances(request.allowances());
        payroll.setDeductions(request.deductions());
        payroll.setPayPeriod(request.payPeriod());

        return toResponse(payrollRepository.save(payroll));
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
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Payroll not found with id: " + id));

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
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Payroll not found with id: " + id));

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
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Payroll not found with id: " + id));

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
