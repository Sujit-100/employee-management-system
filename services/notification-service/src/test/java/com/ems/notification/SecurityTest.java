package com.ems.notification;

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
        "spring.datasource.url=jdbc:h2:mem:notification_security;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false"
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

        call(HttpMethod.GET, "/api/notifications/other", null, null)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate",
                        containsString("Bearer")))
                .andExpect(jsonPath("$.message").exists());

        for (String token : new String[]{
                "not-a-token",
                TestTokens.expired("ADMIN"),
                TestTokens.forged("ADMIN"),
                TestTokens.wrongIssuer("ADMIN")}) {
            call(HttpMethod.GET, "/api/notifications/other", token, null)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").exists());
        }
    }

    @Test
    void shouldFollowRoles() throws Exception {

        String body = """
                {"recipient":"a@example.com","subject":"Hi","message":"Hi",
                 "channel":"EMAIL"}
                """;

        call(HttpMethod.GET, "/api/notifications/health", null, null)
                .andExpect(status().isOk());
        call(HttpMethod.POST, "/api/notifications", null, body)
                .andExpect(status().isUnauthorized());
        expect(201, HttpMethod.POST, "/api/notifications", body,
                "ADMIN", "HR");
        expect(403, HttpMethod.POST, "/api/notifications", body,
                "FINANCE", "EMPLOYEE");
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
