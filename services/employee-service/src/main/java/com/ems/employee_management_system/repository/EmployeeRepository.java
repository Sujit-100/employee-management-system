
package com.ems.employee_management_system.repository;

import com.ems.employee_management_system.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {


    // Rejected employees do not block their email, so onboarding can be retried
    @Query("""
            select count(e) > 0 from Employee e
            where e.email = :email
            and (e.status is null
                 or e.status <> com.ems.employee_management_system.entity.EmployeeStatus.REJECTED)
            """)
    boolean existsByEmail(String email);

    @Query("""
            select count(e) > 0 from Employee e
            where e.email = :email and e.id <> :id
            and (e.status is null
                 or e.status <> com.ems.employee_management_system.entity.EmployeeStatus.REJECTED)
            """)
    boolean existsByEmailAndIdNot(String email, Long id);
}
