package com.ems.employee_management_system;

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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Real tokens and the real rules, called directly without the gateway
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:employee_security",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.listener.auto-startup=false",
        "outbox.publisher.enabled=false"
})
@AutoConfigureMockMvc
class SecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String keys = TestTokens.startKeyServer();
        registry.add(
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> keys);
    }

    @Test
    void shouldAnswer401WithoutValidToken() throws Exception {

        call(HttpMethod.GET, "/api/employees", null, null)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate",
                        containsString("Bearer")))
                .andExpect(jsonPath("$.message").exists());

        for (String token : new String[]{
                "not-a-token",
                TestTokens.expired("ADMIN"),
                TestTokens.forged("ADMIN"),
                TestTokens.wrongIssuer("ADMIN")}) {
            call(HttpMethod.GET, "/api/employees", token, null)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").exists());
        }
    }

    @Test
    void shouldFollowRoles() throws Exception {

        String asha = """
                {"name":"Asha","email":"%s@example.com","salary":500,
                 "department":"IT","joiningDate":"2027-01-04"}
                """;

        expect(200, HttpMethod.GET, "/api/employees", null,
                "ADMIN", "HR", "FINANCE");
        expect(403, HttpMethod.GET, "/api/employees", null, "EMPLOYEE");

        expect(200, HttpMethod.POST, "/api/employees",
                asha.formatted("admin"), "ADMIN");
        expect(200, HttpMethod.POST, "/api/employees",
                asha.formatted("hr"), "HR");
        expect(202, HttpMethod.POST, "/api/employees/onboarding",
                asha.formatted("onboarding"), "HR");

        expect(403, HttpMethod.POST, "/api/employees",
                asha.formatted("no"), "FINANCE", "EMPLOYEE");
        expect(403, HttpMethod.POST, "/api/employees/onboarding",
                asha.formatted("no"), "FINANCE", "EMPLOYEE");
        expect(403, HttpMethod.GET, "/api/employees/onboarding/x", null,
                "FINANCE", "EMPLOYEE");
        expect(403, HttpMethod.PUT, "/api/employees/1",
                asha.formatted("no"), "FINANCE", "EMPLOYEE");
        expect(403, HttpMethod.DELETE, "/api/employees/1", null,
                "FINANCE", "EMPLOYEE");
    }

    @Test
    void shouldLetEmployeeReadOnlyOwnRecord() throws Exception {

        // 404 because the record does not exist, but access was allowed
        call(HttpMethod.GET, "/api/employees/7001",
                TestTokens.valid("EMPLOYEE", 7001L), null)
                .andExpect(status().isNotFound());

        call(HttpMethod.GET, "/api/employees/7002",
                TestTokens.valid("EMPLOYEE", 7001L), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").exists());

        // Registered but not linked to an employee yet
        call(HttpMethod.GET, "/api/employees/7001",
                TestTokens.valid("EMPLOYEE", null), null)
                .andExpect(status().isForbidden());

        // Reading the own record does not mean changing it
        call(HttpMethod.DELETE, "/api/employees/7001",
                TestTokens.valid("EMPLOYEE", 7001L), null)
                .andExpect(status().isForbidden());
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
