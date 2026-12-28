package com.ems.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

// First check: stops requests that no role rule allows. The services check
// again, and only they know which records belong to whom.
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http) {

        // 401: no token, or an expired or forged one
        ServerAuthenticationEntryPoint unauthorized = (exchange, ex) -> {
            exchange.getResponse().getHeaders()
                    .set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            return writeMessage(exchange, HttpStatus.UNAUTHORIZED,
                    "Please log in with a valid token");
        };

        // 403: valid token, but not allowed to do this
        ServerAccessDeniedHandler forbidden = (exchange, ex) ->
                writeMessage(exchange, HttpStatus.FORBIDDEN,
                        "You do not have permission to do this");

        return http
                // No cookies or sessions: every request brings its token
                .csrf(csrf -> csrf.disable())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .authorizeExchange(exchanges -> exchanges
                        // Open to everyone
                        .pathMatchers(HttpMethod.POST,
                                "/api/auth/register", "/api/auth/login",
                                "/api/auth/refresh", "/api/auth/logout",
                                "/api/auth/password-reset")
                        .permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/auth/password")
                        .authenticated()
                        .pathMatchers(HttpMethod.GET,
                                "/api/notifications/health",
                                "/actuator/health")
                        .permitAll()

                        // Reading employees and own records
                        .pathMatchers(HttpMethod.GET, "/api/employees")
                        .hasAnyRole("ADMIN", "HR", "FINANCE")
                        .pathMatchers(HttpMethod.GET,
                                "/api/employees/{id}",
                                "/api/payroll/{id}",
                                "/api/payroll/employee/{employeeId}",
                                "/api/attendance/{id}",
                                "/api/attendance/employee/{employeeId}",
                                "/api/auth/me")
                        .authenticated()

                        // Everything else of each service
                        .pathMatchers("/api/employees/**",
                                "/api/attendance/**",
                                "/api/notifications/**")
                        .hasAnyRole("ADMIN", "HR")
                        .pathMatchers("/api/payroll/**")
                        .hasAnyRole("ADMIN", "FINANCE")
                        .anyExchange().hasRole("ADMIN"))
                .oauth2ResourceServer(server -> server
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .build();
    }

    private Mono<Void> writeMessage(
            ServerWebExchange exchange, HttpStatus status, String message) {

        byte[] body = ("{\"message\":\"" + message + "\"}")
                .getBytes(StandardCharsets.UTF_8);

        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        return response.writeWith(Mono.just(
                response.bufferFactory().wrap(body)));
    }
}
