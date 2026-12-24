package com.ems.attendance.repository;

import com.ems.attendance.entity.EmployeeSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeSnapshotRepository
        extends JpaRepository<EmployeeSnapshot, Long> {

    boolean existsByEmployeeIdAndActiveFalse(Long employeeId);
}
