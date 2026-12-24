package com.ems.payroll.repository;

import com.ems.payroll.entity.ProcessedCommand;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedCommandRepository
        extends JpaRepository<ProcessedCommand, String> {
}
