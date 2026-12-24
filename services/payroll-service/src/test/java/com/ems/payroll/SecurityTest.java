package com.ems.payroll;

import com.ems.payroll.entity.Payroll;
import com.ems.payroll.repository.PayrollRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Real tokens and the real rules, called directly without the gateway
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:payroll_security",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
class SecurityTest {

    private static final AtomicReference<String> RECEIVED =
            new AtomicReference<>();

    @Autowired
    private PayrollRepository payrollRepository;

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String keys = TestTokens.startKeyServer();
        registry.add(
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> keys);
        String employeeService = startEmployeeService();
        registry.add("spring.cloud.discovery.client.simple.instances"
                + ".employee-service[0].uri", () -> employeeService);
    }

    @Test
    void shouldAnswer401WithoutValidToken() throws Exception {

        call(HttpMethod.GET, "/api/payroll", null, null)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate",
                        containsString("Bearer")))
                .andExpect(jsonPath("$.message").exists());

        for (String token : new String[]{
                "not-a-token",
                TestTokens.expired("ADMIN"),
                TestTokens.forged("ADMIN"),
                TestTokens.wrongIssuer("ADMIN")}) {
            call(HttpMethod.GET, "/api/payroll", token, null)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").exists());
        }
    }

    @Test
    void shouldFollowRoles() throws Exception {

        String body = """
                {"employeeId":7,"basicSalary":1,"allowances":0,"deductions":0,"payPeriod":"2027-01-31"}
                """;

        expect(200, HttpMethod.GET, "/api/payroll", null, "ADMIN", "FINANCE");
        expect(403, HttpMethod.GET, "/api/payroll", null, "HR", "EMPLOYEE");
        expect(403, HttpMethod.POST, "/api/payroll", body, "HR", "EMPLOYEE");
        expect(403, HttpMethod.PUT, "/api/payroll/1", body, "HR", "EMPLOYEE");
        expect(403, HttpMethod.DELETE, "/api/payroll/1", null, "HR", "EMPLOYEE");
        // Allowed, but there is no such record
        expect(404, HttpMethod.PUT, "/api/payroll/999", body, "ADMIN", "FINANCE");
        expect(404, HttpMethod.DELETE, "/api/payroll/999", null, "ADMIN", "FINANCE");
    }

    @Test
    void shouldLetEmployeeReadOnlyOwnRecords() throws Exception {

        Long own = save(7L);
        Long other = save(8L);
        String token = TestTokens.valid("EMPLOYEE", 7L);

        call(HttpMethod.GET, "/api/payroll/" + own, token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(7));
        call(HttpMethod.GET, "/api/payroll/employee/7", token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        call(HttpMethod.GET, "/api/payroll/" + other, token, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.employeeId").doesNotExist());
        call(HttpMethod.GET, "/api/payroll/employee/8", token, null)
                .andExpect(status().isForbidden());

        // Registered but not linked to an employee yet
        call(HttpMethod.GET, "/api/payroll/" + own,
                TestTokens.valid("EMPLOYEE", null), null)
                .andExpect(status().isForbidden());

        // Reading own records does not mean changing them
        call(HttpMethod.DELETE, "/api/payroll/" + own, token, null)
                .andExpect(status().isForbidden());
    }

    private Long save(Long employeeId) {

        Payroll payroll = new Payroll();
        payroll.setEmployeeId(employeeId);
        payroll.setBasicSalary(BigDecimal.TEN);
        payroll.setAllowances(BigDecimal.ZERO);
        payroll.setDeductions(BigDecimal.ZERO);
        payroll.setPayPeriod(LocalDate.parse("2027-01-31"));

        return payrollRepository.save(payroll).getId();
    }

    // The RestClient call must carry the token of the user who is asking
    @Test
    void shouldPassTokenToEmployeeService() throws Exception {

        String body = """
                {"employeeId":%d,"basicSalary":1,"allowances":0,
                 "deductions":0,"payPeriod":"2027-01-31"}
                """;
        String token = TestTokens.valid("FINANCE", null);

        call(HttpMethod.POST, "/api/payroll", token, body.formatted(21))
                .andExpect(status().isCreated());
        assertEquals("Bearer " + token, RECEIVED.get());

        call(HttpMethod.POST, "/api/payroll", token, body.formatted(404))
                .andExpect(status().isNotFound());

        // The Circuit Breaker still answers for a broken employee-service
        call(HttpMethod.POST, "/api/payroll", token, body.formatted(500))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void shouldProtectActuator() throws Exception {

        call(HttpMethod.GET, "/actuator/health", null, null)
                .andExpect(status().isOk());
        call(HttpMethod.GET, "/actuator/metrics", null, null)
                .andExpect(status().isUnauthorized());
        expect(403, HttpMethod.GET, "/actuator/metrics", null, "FINANCE");
        expect(200, HttpMethod.GET, "/actuator/metrics", null, "ADMIN");
    }

    // Answers with the number at the end of the URL, 200 for all others
    private static String startEmployeeService() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(
                    InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/api/employees/", exchange -> {
                RECEIVED.set(exchange.getRequestHeaders()
                        .getFirst("Authorization"));
                String path = exchange.getRequestURI().getPath();
                exchange.sendResponseHeaders(
                        path.endsWith("/404") ? 404
                                : path.endsWith("/500") ? 500 : 200, -1);
                exchange.close();
            });
            server.start();
            return "http://localhost:" + server.getAddress().getPort();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void expect(int status, HttpMethod method, String url,
                        String body, String... roles) throws Exception {
        for (String role : roles) {
            call(method, url, TestTokens.valid(role, null), body)
                    .andExpect(status().is(status));
        }
    }

    private ResultActions call(HttpMethod method, String url, String token,
                               String body) throws Exception {

        MockHttpServletRequestBuilder request = request(method, url);

        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        return mockMvc.perform(request);
    }
}
