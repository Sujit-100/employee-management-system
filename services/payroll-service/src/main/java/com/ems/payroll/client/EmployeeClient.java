package com.ems.payroll.client;

import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.AbstractOAuth2Token;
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

        // Read here, because the Circuit Breaker makes the call in another
        // thread, which does not know the current user
        String token = currentToken();

        return circuitBreakerFactory
                .create("employeeService")
                .run(
                        () -> checkEmployee(employeeId, token),
                        throwable -> fallback(employeeId, throwable)
                );
    }

    private boolean checkEmployee(Long employeeId, String token) {

        try {
            restClient.get()
                    .uri("/api/employees/{id}", employeeId)
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .toBodilessEntity();

            return true;

        } catch (HttpClientErrorException.NotFound ex) {
            return false;
        }
    }

    // employee-service checks the token of the user who is asking, so
    // payroll-service gets no more rights than that user
    private String currentToken() {
        return ((AbstractOAuth2Token) SecurityContextHolder.getContext()
                .getAuthentication()
                .getCredentials()).getTokenValue();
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