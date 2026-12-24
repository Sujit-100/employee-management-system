package com.ems.auth;

import com.ems.auth.entity.Role;
import com.ems.auth.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:auth",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "auth.admin.email=Admin@example.com",
        "auth.admin.password=" + AuthServiceTest.PASSWORD
})
@AutoConfigureMockMvc
class AuthServiceTest {

    // Only for the in-memory test database
    static final String PASSWORD = "only-for-tests";

    private static final String ADMIN = "admin@example.com";
    private static final String ASHA = "asha@example.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    // A new signing key for every test run
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String key = Base64.getEncoder().encodeToString(
                generator.generateKeyPair().getPrivate().getEncoded());
        registry.add("auth.jwt.private-key", () -> key);
    }

    @BeforeEach
    void keepOnlyAdmin() {
        userRepository.findAll().stream()
                .filter(user -> user.getRole() != Role.ADMIN
                        || !user.getEmail().equals(ADMIN))
                .forEach(userRepository::delete);
    }

    @Test
    void shouldRegisterAsEmployeeAndStoreOnlyHash() throws Exception {

        // A role in the request has no effect
        call(HttpMethod.POST, "/api/auth/register", null, """
                {"email":"Asha@Example.com","password":"%s",
                 "role":"ADMIN","employeeId":1}
                """.formatted(PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(ASHA))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.employeeId").isEmpty())
                .andExpect(content().string(not(containsString("assword"))));

        String hash = userRepository.findByEmail(ASHA)
                .orElseThrow().getPasswordHash();
        assertTrue(hash.startsWith("$2"));

        // Upper case does not make it another account
        register("ASHA@example.com", PASSWORD)
                .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectBadRegistration() throws Exception {

        register("not-an-email", PASSWORD)
                .andExpect(status().isBadRequest());
        register(ASHA, "short").andExpect(status().isBadRequest());
        // 40 characters but more than 72 bytes
        register(ASHA, "\u20ac".repeat(40)).andExpect(status().isBadRequest());
        // Broken JSON must be 400 and not 401
        call(HttpMethod.POST, "/api/auth/register", null, "{")
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldLoginWithExpiringToken() throws Exception {

        Jwt token = jwtDecoder.decode(login(ADMIN));

        assertEquals("ems-auth-service", token.getClaimAsString("iss"));
        assertEquals(List.of("ADMIN"), token.getClaimAsStringList("roles"));
        assertEquals(Duration.ofMinutes(30), Duration.between(
                token.getIssuedAt(), token.getExpiresAt()));
        assertFalse(token.hasClaim("employee_id"));
    }

    @Test
    void shouldAnswerSameForEveryFailedLogin() throws Exception {

        register(ASHA, PASSWORD).andExpect(status().isCreated());
        access(ASHA, "EMPLOYEE", null, false).andExpect(status().isOk());

        // Wrong password, unknown email and disabled account
        for (String[] attempt : new String[][]{
                {ADMIN, "wrong-password"},
                {"nobody@example.com", PASSWORD},
                {ASHA, PASSWORD}}) {
            tryLogin(attempt[0], attempt[1])
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message")
                            .value("Invalid email or password"));
        }
    }

    @Test
    void shouldBlockGuessingEvenAtTheSameTime() throws Exception {

        register("guess@example.com", PASSWORD)
                .andExpect(status().isCreated());

        // 20 guesses at once, for a real and for an unknown email
        for (String email : new String[]{
                "guess@example.com", "guess-unknown@example.com"}) {

            List<Integer> answers = IntStream.range(0, 20).parallel()
                    .mapToObj(i -> statusOfWrongLogin(email))
                    .toList();

            assertEquals(5, Collections.frequency(answers, 401));
            assertEquals(15, Collections.frequency(answers, 429));
        }

        // Blocked even with the right password, in any spelling
        tryLogin("GUESS@example.com", PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").exists());

        // Other users are not affected
        login(ADMIN);
    }

    private int statusOfWrongLogin(String email) {
        try {
            return tryLogin(email, "wrong-password")
                    .andReturn().getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void shouldLetOnlyAdminChangeAccess() throws Exception {

        register(ASHA, PASSWORD).andExpect(status().isCreated());
        String employee = login(ASHA);

        call(HttpMethod.GET, "/api/auth/users", employee, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").exists());
        call(HttpMethod.PUT, "/api/auth/users/" + id(ASHA) + "/access",
                employee, """
                {"role":"ADMIN","enabled":true}""")
                .andExpect(status().isForbidden());

        access(ASHA, "HR", 7L, true).andExpect(status().isOk());

        // The next token has the new rights
        Jwt token = jwtDecoder.decode(login(ASHA));
        assertEquals(List.of("HR"), token.getClaimAsStringList("roles"));
        assertEquals(7L, (Long) token.getClaim("employee_id"));

        // One employee, one user
        register("other@example.com", PASSWORD)
                .andExpect(status().isCreated());
        access("other@example.com", "EMPLOYEE", 7L, true)
                .andExpect(status().isConflict());

        // An ADMIN cannot lock themselves out
        access(ADMIN, "EMPLOYEE", null, true)
                .andExpect(status().isConflict());
    }

    @Test
    void shouldAnswer401WithoutValidToken() throws Exception {

        String expired = jwtEncoder.encode(JwtEncoderParameters.from(
                JwtClaimsSet.builder()
                        .issuer("ems-auth-service")
                        .subject("1")
                        .issuedAt(Instant.now().minusSeconds(600))
                        .expiresAt(Instant.now().minusSeconds(120))
                        .claim("roles", List.of("ADMIN"))
                        .build())).getTokenValue();

        for (String token : new String[]{null, "not-a-token", expired}) {
            call(HttpMethod.GET, "/api/auth/me", token, null)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").exists());
        }

        call(HttpMethod.GET, "/api/auth/me", login(ADMIN), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ADMIN));
    }

    @Test
    void shouldPublishOnlyPublicKey() throws Exception {

        call(HttpMethod.GET, "/api/auth/jwks", null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].n").exists())
                .andExpect(jsonPath("$.keys[0].d").doesNotExist())
                .andExpect(jsonPath("$.keys[0].p").doesNotExist());
    }

    private Long id(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    private ResultActions access(String email, String role, Long employeeId,
                                 boolean enabled) throws Exception {
        return call(HttpMethod.PUT,
                "/api/auth/users/" + id(email) + "/access", login(ADMIN), """
                {"role":"%s","employeeId":%s,"enabled":%s}
                """.formatted(role, employeeId, enabled));
    }

    private ResultActions register(String email, String password)
            throws Exception {
        return call(HttpMethod.POST, "/api/auth/register", null, """
                {"email":"%s","password":"%s"}
                """.formatted(email, password));
    }

    private ResultActions tryLogin(String email, String password)
            throws Exception {
        return call(HttpMethod.POST, "/api/auth/login", null, """
                {"email":"%s","password":"%s"}
                """.formatted(email, password));
    }

    private String login(String email) throws Exception {
        return JsonPath.read(tryLogin(email, PASSWORD)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(),
                "$.accessToken");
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
