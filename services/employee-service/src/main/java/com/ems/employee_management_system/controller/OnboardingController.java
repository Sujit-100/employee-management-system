package com.ems.employee_management_system.controller;

import com.ems.employee_management_system.dto.OnboardingRequest;
import com.ems.employee_management_system.dto.OnboardingResponse;
import com.ems.employee_management_system.service.OnboardingService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/employees/onboarding")
public class OnboardingController {

    private final OnboardingService onboardingService;

    public OnboardingController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    // Accepted: the other services do their part in the background
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OnboardingResponse startOnboarding(
            @Valid @RequestBody OnboardingRequest request) {

        return onboardingService.startOnboarding(request);
    }

    @GetMapping("/{onboardingId}")
    public OnboardingResponse getOnboarding(
            @PathVariable String onboardingId) {

        return onboardingService.getOnboarding(onboardingId);
    }
}
