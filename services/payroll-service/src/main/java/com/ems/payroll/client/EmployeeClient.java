package com.ems.payroll.client;

import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Component
public class EmployeeClient {

    private final RestClient restClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    public EmployeeClient(
            @LoadBalanced RestClient.Builder builder,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory) {

        this.restClient = builder
                .baseUrl("http://employee-service")
                .build();

        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public boolean employeeExists(Long employeeId) {

        return circuitBreakerFactory
                .create("employeeService")
                .run(
                        () -> checkEmployee(employeeId),
                        throwable -> fallback(employeeId, throwable)
                );
    }

    private boolean checkEmployee(Long employeeId) {

        try {
            restClient.get()
                    .uri("/api/employees/{id}", employeeId)
                    .retrieve()
                    .toBodilessEntity();

            return true;

        } catch (HttpClientErrorException.NotFound ex) {
            return false;
        }
    }

    private boolean fallback(Long employeeId, Throwable throwable) {

        System.out.println(
                "Circuit Breaker fallback triggered for employee: "
                        + employeeId
        );

        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Employee Service is temporarily unavailable",
                throwable
        );
    }
}