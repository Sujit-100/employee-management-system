package com.ems.gateway;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.netty.http.client.HttpClient;

import static org.junit.jupiter.api.Assertions.assertThrows;

// No service is running here. 503 means the gateway let the request through.
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "eureka.client.enabled=false")
class GatewaySecurityTest {

    private static final int PASSED = 503;

    @LocalServerPort
    private int port;

    private WebTestClient client;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestCertificate.register(registry);
        String keys = TestTokens.startKeyServer();
        registry.add(
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> keys);
    }

    @BeforeEach
    void connect() throws Exception {
        SslContext trust = SslContextBuilder.forClient()
                .trustManager(TestCertificate.CERTIFICATE)
                .build();
        client = WebTestClient
                .bindToServer(new ReactorClientHttpConnector(HttpClient.create()
                        .secure(ssl -> ssl.sslContext(trust))))
                .baseUrl("https://localhost:" + port)
                .build();
    }

    @Test
    void shouldOnlyAnswerHttps() {

        assertThrows(WebClientRequestException.class, () ->
                WebTestClient.bindToServer()
                        .baseUrl("http://localhost:" + port).build()
                        .get().uri("/actuator/health").exchange());

        call(HttpMethod.GET, "/actuator/health", null)
                .expectStatus().isOk()
                .expectHeader().exists("Strict-Transport-Security");
    }

    @Test
    void shouldAnswer401WithoutValidToken() {

        for (String token : new String[]{
                null,
                "not-a-token",
                TestTokens.expired("ADMIN"),
                TestTokens.forged("ADMIN"),
                TestTokens.wrongIssuer("ADMIN")}) {
            call(HttpMethod.GET, "/api/employees", token)
                    .expectStatus().isUnauthorized()
                    .expectHeader().exists(HttpHeaders.WWW_AUTHENTICATE)
                    .expectBody().jsonPath("$.message").exists();
        }
    }

    @Test
    void shouldKeepLoginAndRegistrationOpen() {

        for (String url : new String[]{
                "/api/auth/login", "/api/auth/register", "/api/auth/refresh",
                "/api/auth/logout", "/api/auth/password-reset"}) {
            call(HttpMethod.POST, url, null)
                    .expectStatus().isEqualTo(PASSED);
        }
        call(HttpMethod.POST, "/api/auth/password", null)
                .expectStatus().isUnauthorized();
        call(HttpMethod.GET, "/api/notifications/health", null)
                .expectStatus().isEqualTo(PASSED);
    }

    @Test
    void shouldFollowRoles() {

        expect(HttpMethod.GET, "/api/employees", "ADMIN", "HR", "FINANCE");
        expect(HttpMethod.POST, "/api/employees", "ADMIN", "HR");
        expect(HttpMethod.PUT, "/api/employees/1", "ADMIN", "HR");
        expect(HttpMethod.DELETE, "/api/employees/1", "ADMIN", "HR");
        expect(HttpMethod.POST, "/api/employees/onboarding", "ADMIN", "HR");
        expect(HttpMethod.GET, "/api/employees/onboarding/x", "ADMIN", "HR");
        expect(HttpMethod.GET, "/api/payroll", "ADMIN", "FINANCE");
        expect(HttpMethod.POST, "/api/payroll", "ADMIN", "FINANCE");
        expect(HttpMethod.DELETE, "/api/payroll/1", "ADMIN", "FINANCE");
        expect(HttpMethod.GET, "/api/attendance", "ADMIN", "HR");
        expect(HttpMethod.GET, "/api/attendance/date/2027-01-04",
                "ADMIN", "HR");
        expect(HttpMethod.POST, "/api/attendance", "ADMIN", "HR");
        expect(HttpMethod.POST, "/api/notifications", "ADMIN", "HR");
        expect(HttpMethod.GET, "/api/auth/users", "ADMIN");
        expect(HttpMethod.PUT, "/api/auth/users/1/access", "ADMIN");
        expect(HttpMethod.POST, "/api/auth/users/1/password-reset", "ADMIN");
        expect(HttpMethod.POST, "/api/auth/password",
                "ADMIN", "HR", "FINANCE", "EMPLOYEE");

        // The services decide whether the record belongs to the user
        for (String url : new String[]{
                "/api/employees/1", "/api/payroll/1",
                "/api/payroll/employee/1", "/api/attendance/1",
                "/api/attendance/employee/1", "/api/auth/me"}) {
            expect(HttpMethod.GET, url, "ADMIN", "HR", "FINANCE", "EMPLOYEE");
        }
    }

    // These roles pass, all others get 403
    private void expect(HttpMethod method, String url, String... allowed) {

        for (String role : new String[]{
                "ADMIN", "HR", "FINANCE", "EMPLOYEE"}) {
            call(method, url, TestTokens.valid(role, null))
                    .expectStatus().isEqualTo(
                            java.util.List.of(allowed).contains(role)
                                    ? PASSED : 403);
        }
    }

    private WebTestClient.ResponseSpec call(
            HttpMethod method, String url, String token) {

        return client.method(method).uri(url)
                .headers(headers -> {
                    if (token != null) {
                        headers.setBearerAuth(token);
                    }
                })
                .exchange();
    }
}
