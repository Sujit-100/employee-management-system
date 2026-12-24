package com.ems.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayConfig {

    @Bean
    public RouteLocator customRoutes(RouteLocatorBuilder builder) {

        return builder.routes()

                .route("auth-service", r -> r
                        .path("/api/auth/**")
                        .uri("lb://auth-service"))

                .route("employee-service", r -> r
                        .path("/api/employees", "/api/employees/**")
                        .uri("lb://employee-service"))

                .route("payroll-service", r -> r
                        .path("/api/payroll", "/api/payroll/**")
                        .uri("lb://payroll-service"))

                .route("attendance-service", r -> r
                        .path("/api/attendance", "/api/attendance/**")
                        .uri("lb://attendance-service"))

                .route("notification-service", r -> r
                        .path("/api/notifications", "/api/notifications/**")
                        .uri("lb://notification-service"))

                .build();
    }
}