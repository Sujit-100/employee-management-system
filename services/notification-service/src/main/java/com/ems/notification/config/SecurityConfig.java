package com.ems.notification.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.servlet.JwkSetUriJwtDecoderBuilderCustomizer;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

// Checks the token of every request, also when it does not come through the
// gateway. The rules per role are in the controllers.
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        // 401: no token, or an expired or forged one
        AuthenticationEntryPoint unauthorized = (request, response, ex) -> {
            new BearerTokenAuthenticationEntryPoint()
                    .commence(request, response, ex);
            writeMessage(response, HttpStatus.UNAUTHORIZED,
                    "Please log in with a valid token");
        };

        // 403: valid token, but not allowed to do this
        AccessDeniedHandler forbidden = (request, response, ex) ->
                writeMessage(response, HttpStatus.FORBIDDEN,
                        "You do not have permission to do this");

        return http
                // No cookies or sessions: every request brings its token
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        // Error pages of requests that were already checked
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/notifications/health").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .build();
    }

    // Keep the public key, so tokens can be checked while auth-service is
    // down. An unknown key is still fetched.
    @Bean
    public JwkSetUriJwtDecoderBuilderCustomizer keepPublicKey() {
        return builder -> builder.cache(new ConcurrentMapCache("jwks"));
    }

    private void writeMessage(
            HttpServletResponse response, HttpStatus status, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }
}
