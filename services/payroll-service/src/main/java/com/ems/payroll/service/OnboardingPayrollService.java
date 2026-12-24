package com.ems.payroll.service;

import com.ems.payroll.entity.Payroll;
import com.ems.payroll.entity.ProcessedCommand;
import com.ems.payroll.event.OnboardingReply;
import com.ems.payroll.event.OnboardingReplyType;
import com.ems.payroll.event.PayrollCommand;
import com.ems.payroll.repository.PayrollRepository;
import com.ems.payroll.repository.ProcessedCommandRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

@Service
public class OnboardingPayrollService {

    private final PayrollRepository payrollRepository;
    private final ProcessedCommandRepository processedCommandRepository;

    public OnboardingPayrollService(
            PayrollRepository payrollRepository,
            ProcessedCommandRepository processedCommandRepository) {

        this.payrollRepository = payrollRepository;
        this.processedCommandRepository = processedCommandRepository;
    }

    // The payroll change and the remembered answer are saved together
    @Transactional
    public OnboardingReply handle(PayrollCommand command) {

        String commandId = command.onboardingId() + ":" + command.type();

        ProcessedCommand earlier = processedCommandRepository
                .findById(commandId)
                .orElse(null);

        if (earlier != null) {
            return new OnboardingReply(command.onboardingId(),
                    earlier.getReplyType(), earlier.getReason());
        }

        OnboardingReply reply = switch (command.type()) {
            case CREATE -> createPayroll(command);
            case CANCEL -> cancelPayroll(command);
        };

        processedCommandRepository.save(new ProcessedCommand(
                commandId, reply.type(), reply.reason(), Instant.now()));

        return reply;
    }

    private OnboardingReply createPayroll(PayrollCommand command) {

        if (command.basicSalary().signum() <= 0) {
            return new OnboardingReply(command.onboardingId(),
                    OnboardingReplyType.PAYROLL_REJECTED,
                    "Salary must be greater than zero");
        }

        Payroll payroll = new Payroll();

        payroll.setOnboardingId(command.onboardingId());
        payroll.setEmployeeId(command.employeeId());
        payroll.setBasicSalary(command.basicSalary());
        payroll.setAllowances(BigDecimal.ZERO);
        payroll.setDeductions(BigDecimal.ZERO);
        payroll.setPayPeriod(command.joiningDate());

        payrollRepository.save(payroll);

        return new OnboardingReply(command.onboardingId(),
                OnboardingReplyType.PAYROLL_CREATED, null);
    }

    // Compensation: removes only the payroll of this onboarding
    private OnboardingReply cancelPayroll(PayrollCommand command) {

        payrollRepository.deleteByOnboardingId(command.onboardingId());

        return new OnboardingReply(command.onboardingId(),
                OnboardingReplyType.PAYROLL_CANCELLED, null);
    }
}
