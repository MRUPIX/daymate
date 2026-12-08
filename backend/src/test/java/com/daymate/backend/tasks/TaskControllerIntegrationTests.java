package com.daymate.backend.tasks;

import java.time.LocalDate;

import com.daymate.backend.auth.AuthRateLimitEventRepository;
import com.daymate.backend.auth.UserAccountRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:daymate-tasks;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.auth.jwt-expiration=PT1H",
        "app.auth.rate-limit.public-max-requests=100"
})
@AutoConfigureMockMvc
class TaskControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private AuthRateLimitEventRepository rateLimitRepository;

    @BeforeEach
    void cleanDatabase() {
        taskRepository.deleteAll();
        userRepository.deleteAll();
        rateLimitRepository.deleteAll();
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));
    }

    @Test
    void createsListsFiltersTogglesUpdatesAndDeletesTasks() throws Exception {
        String token = signupAndGetToken("sara_ahmadi", "sara@example.com");
        LocalDate today = LocalDate.now();
        LocalDate tomorrow = today.plusDays(1);

        MvcResult createdToday = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "جلسه با تیم طراحی",
                                  "description": "مرور بازخوردها",
                                  "priority": "high",
                                  "category": "work",
                                  "schedule": "today",
                                  "dueTime": "09:30"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("جلسه با تیم طراحی"))
                .andExpect(jsonPath("$.priority").value("high"))
                .andExpect(jsonPath("$.category").value("work"))
                .andExpect(jsonPath("$.schedule").value("today"))
                .andExpect(jsonPath("$.dueDate").value(today.toString()))
                .andExpect(jsonPath("$.dueTime").value("09:30"))
                .andExpect(jsonPath("$.completed").value(false))
                .andReturn();

        Number taskIdNumber = JsonPath.read(createdToday.getResponse().getContentAsString(), "$.id");
        long taskId = taskIdNumber.longValue();

        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "خرید هفتگی",
                                  "priority": "low",
                                  "category": "personal",
                                  "schedule": "tomorrow",
                                  "dueTime": "18:00"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dueDate").value(tomorrow.toString()))
                .andExpect(jsonPath("$.schedule").value("tomorrow"));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .param("scope", "today")
                        .param("priority", "high")
                        .param("search", "طراحی"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(taskId));

        mockMvc.perform(patch("/api/tasks/{id}/toggle", taskId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.overdue").value(false));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .param("scope", "completed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(taskId));

        mockMvc.perform(put("/api/tasks/{id}", taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "جلسه نهایی طراحی",
                                  "description": "نهایی‌سازی کامپوننت‌ها",
                                  "priority": "medium",
                                  "category": "health",
                                  "dueDate": "%s",
                                  "dueTime": "14:15",
                                  "completed": false
                                }
                                """.formatted(today)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("جلسه نهایی طراحی"))
                .andExpect(jsonPath("$.priority").value("medium"))
                .andExpect(jsonPath("$.category").value("health"))
                .andExpect(jsonPath("$.dueTime").value("14:15"))
                .andExpect(jsonPath("$.completed").value(false));

        mockMvc.perform(delete("/api/tasks/{id}", taskId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tasks/{id}", taskId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("task_not_found"));
    }

    @Test
    void rejectsInvalidTaskPayloadsWithFieldErrors() throws Exception {
        String token = signupAndGetToken("ali_reza", "ali@example.com");

        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "   "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.title").exists());

        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Valid title",
                                  "priority": "urgent"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.priority").exists());
    }

    @Test
    void enforcesUserIsolationAcrossTaskOperations() throws Exception {
        String ownerToken = signupAndGetToken("owner_user", "owner@example.com");
        String otherToken = signupAndGetToken("other_user", "other@example.com");

        MvcResult created = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Private task",
                                  "priority": "high",
                                  "category": "work"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long taskId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(patch("/api/tasks/{id}/toggle", taskId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("task_not_found"));

        mockMvc.perform(delete("/api/tasks/{id}", taskId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsDashboardSummaryCalendarAndStatistics() throws Exception {
        String token = signupAndGetToken("stats_user", "stats@example.com");
        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);

        long doneTodayId = createTask(token, "Done today", "high", "work", today, "09:00");
        createTask(token, "Pending today", "medium", "personal", today, "23:55");
        long doneYesterdayId = createTask(token, "Done yesterday", "low", "health", yesterday, "10:00");

        mockMvc.perform(patch("/api/tasks/{id}/toggle", doneTodayId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/tasks/{id}/toggle", doneYesterdayId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/tasks/summary")
                        .header("Authorization", "Bearer " + token)
                        .param("date", today.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.today.total").value(2))
                .andExpect(jsonPath("$.today.completed").value(1))
                .andExpect(jsonPath("$.today.pending").value(1))
                .andExpect(jsonPath("$.today.percentage").value(50))
                .andExpect(jsonPath("$.overall.total").value(3))
                .andExpect(jsonPath("$.overall.completed").value(2))
                .andExpect(jsonPath("$.overall.nextTask.title").value("Pending today"))
                .andExpect(jsonPath("$.byCategory[*].category", hasItem("work")));

        mockMvc.perform(get("/api/tasks/calendar")
                        .header("Authorization", "Bearer " + token)
                        .param("from", yesterday.toString())
                        .param("to", today.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.completed").value(2))
                .andExpect(jsonPath("$.busiestDate").value(today.toString()))
                .andExpect(jsonPath("$.busiestCount").value(2))
                .andExpect(jsonPath("$.tasks", hasSize(3)));

        mockMvc.perform(get("/api/tasks/statistics")
                        .header("Authorization", "Bearer " + token)
                        .param("period", "week"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("week"))
                .andExpect(jsonPath("$.totalCount").value(3))
                .andExpect(jsonPath("$.completedCount").value(2))
                .andExpect(jsonPath("$.completionRate").value(67))
                .andExpect(jsonPath("$.activeDays").value(2))
                .andExpect(jsonPath("$.currentStreak").value(2))
                .andExpect(jsonPath("$.bestStreak").value(2))
                .andExpect(jsonPath("$.points", hasSize(7)));
    }

    @Test
    void parsesAndCreatesTaskFromNaturalLanguagePrompt() throws Exception {
        String token = signupAndGetToken("prompt_user", "prompt@example.com");
        LocalDate tomorrow = LocalDate.now().plusDays(1);

        mockMvc.perform(post("/api/tasks/parse-prompt")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "prompt": "فردا ساعت 4 امتحان دارم"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("امتحان"))
                .andExpect(jsonPath("$.dueDate").value(tomorrow.toString()))
                .andExpect(jsonPath("$.dueTime").value("04:00"))
                .andExpect(jsonPath("$.schedule").value("tomorrow"))
                .andExpect(jsonPath("$.priority").value("high"))
                .andExpect(jsonPath("$.parserSource").value("rules"));

        mockMvc.perform(post("/api/tasks/from-prompt")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "prompt": "فردا ساعت 4 امتحان دارم"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("امتحان"))
                .andExpect(jsonPath("$.dueDate").value(tomorrow.toString()))
                .andExpect(jsonPath("$.dueTime").value("04:00"))
                .andExpect(jsonPath("$.schedule").value("tomorrow"))
                .andExpect(jsonPath("$.priority").value("high"));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("امتحان"));
    }

    private long createTask(
            String token,
            String title,
            String priority,
            String category,
            LocalDate dueDate,
            String dueTime) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "priority": "%s",
                                  "category": "%s",
                                  "dueDate": "%s",
                                  "dueTime": "%s"
                                }
                                """.formatted(title, priority, category, dueDate, dueTime)))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String signupAndGetToken(String username, String email) throws Exception {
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
