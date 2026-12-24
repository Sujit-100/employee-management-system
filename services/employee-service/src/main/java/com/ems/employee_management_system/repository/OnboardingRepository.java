package com.ems.employee_management_system.repository;

import com.ems.employee_management_system.entity.Onboarding;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OnboardingRepository
        extends JpaRepository<Onboarding, String> {
}
