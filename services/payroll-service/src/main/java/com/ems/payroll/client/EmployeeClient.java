package com.ems.payroll.client;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;

@Component
public class EmployeeClient {

    private final RestClient restClient;

    public EmployeeClient(
            @LoadBalanced RestClient.Builder builder) {

        this.restClient = builder
                .baseUrl("http://employee-service")
                .build();
    }

    public boolean employeeExists(Long employeeId) {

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
}