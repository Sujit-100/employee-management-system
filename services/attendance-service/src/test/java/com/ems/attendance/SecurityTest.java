package com.ems.attendance;

import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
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

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Real tokens and the real rules, called directly without the gateway
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:attendance_security",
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

    @Autowired
    private AttendanceRepository attendanceRepository;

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

        call(HttpMethod.GET, "/api/attendance", null, null)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate",
                        containsString("Bearer")))
                .andExpect(jsonPath("$.message").exists());

        for (String token : new String[]{
                "not-a-token",
                TestTokens.expired("ADMIN"),
                TestTokens.forged("ADMIN"),
                TestTokens.wrongIssuer("ADMIN")}) {
            call(HttpMethod.GET, "/api/attendance", token, null)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").exists());
        }
    }

    @Test
    void shouldFollowRoles() throws Exception {

        String body = """
                {"employeeId":7,"attendanceDate":"2027-01-05","status":"PRESENT"}
                """;

        expect(200, HttpMethod.GET, "/api/attendance", null, "ADMIN", "HR");
        expect(403, HttpMethod.GET, "/api/attendance", null, "FINANCE", "EMPLOYEE");
        expect(403, HttpMethod.POST, "/api/attendance", body, "FINANCE", "EMPLOYEE");
        expect(403, HttpMethod.PUT, "/api/attendance/1", body, "FINANCE", "EMPLOYEE");
        expect(403, HttpMethod.DELETE, "/api/attendance/1", null, "FINANCE", "EMPLOYEE");
        // Allowed, but there is no such record
        expect(404, HttpMethod.PUT, "/api/attendance/999", body, "ADMIN", "HR");
        expect(404, HttpMethod.DELETE, "/api/attendance/999", null, "ADMIN", "HR");
    }

    @Test
    void shouldLetEmployeeReadOnlyOwnRecords() throws Exception {

        Long own = save(7L);
        Long other = save(8L);
        String token = TestTokens.valid("EMPLOYEE", 7L);

        call(HttpMethod.GET, "/api/attendance/" + own, token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(7));
        call(HttpMethod.GET, "/api/attendance/employee/7", token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        call(HttpMethod.GET, "/api/attendance/" + other, token, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.employeeId").doesNotExist());
        call(HttpMethod.GET, "/api/attendance/employee/8", token, null)
                .andExpect(status().isForbidden());

        // Registered but not linked to an employee yet
        call(HttpMethod.GET, "/api/attendance/" + own,
                TestTokens.valid("EMPLOYEE", null), null)
                .andExpect(status().isForbidden());

        // Reading own records does not mean changing them
        call(HttpMethod.DELETE, "/api/attendance/" + own, token, null)
                .andExpect(status().isForbidden());
    }

    private Long save(Long employeeId) {

        Attendance attendance = new Attendance();
        attendance.setEmployeeId(employeeId);
        attendance.setAttendanceDate(LocalDate.parse("2027-01-04"));
        attendance.setStatus(AttendanceStatus.PRESENT);

        return attendanceRepository.save(attendance).getId();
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
