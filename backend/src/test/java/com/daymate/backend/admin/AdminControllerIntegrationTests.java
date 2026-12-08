package com.daymate.backend.admin;

import java.util.UUID;

import com.daymate.backend.auth.AuthRateLimitEventRepository;
import com.daymate.backend.auth.AuthSessionRepository;
import com.daymate.backend.auth.UserAccount;
import com.daymate.backend.auth.UserAccountRepository;
import com.daymate.backend.tasks.TaskRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:daymate-admin;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.auth.jwt-expiration=PT1H",
        "app.auth.rate-limit.public-max-requests=100"
})
@AutoConfigureMockMvc
class AdminControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private AuthSessionRepository sessionRepository;

    @Autowired
    private AuthRateLimitEventRepository rateLimitRepository;

    @Autowired
    private AdminSeedConfiguration.AdminSeeder adminSeeder;

    @BeforeEach
    void resetDatabase() {
        taskRepository.deleteAll();
        sessionRepository.deleteAll();
        userRepository.deleteAll();
        rateLimitRepository.deleteAll();
        adminSeeder.seedDefaultAdminIfMissing();
    }

    @Test
    void rejectsUnauthenticatedAndNonAdminRequests() throws Exception {
        mockMvc.perform(get("/api/admin/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));

        String userToken = signupUser("ali_user", "ali@example.com");

        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
    }

    @Test
    void seededAdminManagesUsersTasksAndSessions() throws Exception {
        String adminToken = loginDefaultAdmin();
        String userToken = signupUser("sara_ahmadi", "sara@example.com");

        MvcResult createdTask = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "بررسی گزارش‌ها",
                                  "priority": "high",
                                  "category": "work",
                                  "schedule": "today",
                                  "dueTime": "11:30"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long taskId = ((Number) JsonPath.read(createdTask.getResponse().getContentAsString(), "$.id")).longValue();

        UserAccount sara = userRepository.findByEmail("sara@example.com").orElseThrow();
        UUID saraId = sara.getId();

        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(2))
                .andExpect(jsonPath("$.adminCount").value(1))
                .andExpect(jsonPath("$.totalTasks").value(1))
                .andExpect(jsonPath("$.completedTasks").value(0));

        mockMvc.perform(get("/api/admin/tasks")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].ownerUsername").value("sara_ahmadi"));

        mockMvc.perform(patch("/api/admin/tasks/{taskId}/toggle", taskId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        mockMvc.perform(patch("/api/admin/users/{userId}", saraId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "role": "ADMIN",
                                  "emailVerified": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.emailVerified").value(true));

        mockMvc.perform(patch("/api/admin/users/{userId}", saraId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "role": "USER",
                                  "enabled": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.enabled").value(false));

        // Disabling Sara revokes her active session and blocks login.
        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "identifier": "sara_ahmadi",
                                  "password": "secure-password"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_disabled"));

        mockMvc.perform(delete("/api/admin/tasks/{taskId}", taskId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/admin/users/{userId}", saraId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void preventsAdminFromDisablingOrDeletingSelf() throws Exception {
        String adminToken = loginDefaultAdmin();
        UserAccount admin = userRepository.findByEmail("admin@daymate.local").orElseThrow();

        mockMvc.perform(patch("/api/admin/users/{userId}", admin.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "enabled": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("cannot_modify_self"));

        mockMvc.perform(delete("/api/admin/users/{userId}", admin.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("cannot_modify_self"));
    }

    private String loginDefaultAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "identifier": "admin",
                                  "password": "Admin1234!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private String signupUser(String username, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s",
                                  "password": "secure-password"
                                }
                                """.formatted(username, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }
}
