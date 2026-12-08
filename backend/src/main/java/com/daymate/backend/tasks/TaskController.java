package com.daymate.backend.tasks;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.daymate.backend.common.JwtSubjectExtractor;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;
    private final TaskAnalyticsService analyticsService;
    private final TaskPromptService promptService;

    public TaskController(
            TaskService taskService,
            TaskAnalyticsService analyticsService,
            TaskPromptService promptService) {
        this.taskService = taskService;
        this.analyticsService = analyticsService;
        this.promptService = promptService;
    }

    @GetMapping("/summary")
    TaskAnalyticsService.SummaryResponse summary(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return analyticsService.getSummary(parseUserId(jwt), date);
    }

    @GetMapping("/calendar")
    TaskAnalyticsService.CalendarResponse calendar(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search) {
        return analyticsService.getCalendar(
                parseUserId(jwt),
                from,
                to,
                parseOptionalCategory(category),
                search);
    }

    @GetMapping("/statistics")
    TaskAnalyticsService.StatisticsResponse statistics(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String search) {
        return analyticsService.getStatistics(
                parseUserId(jwt),
                TaskAnalyticsService.StatisticsPeriod.fromParam(period),
                search);
    }

    @GetMapping
    List<TaskService.TaskResponse> listTasks(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        UUID userId = parseUserId(jwt);
        TaskService.TaskFilter filter = new TaskService.TaskFilter(
                TaskService.TaskScope.fromParam(scope),
                parseOptionalPriority(priority),
                parseOptionalCategory(category),
                search,
                date,
                from,
                to);
        return taskService.listTasks(userId, filter);
    }

    @GetMapping("/{id}")
    TaskService.TaskResponse getTask(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        return taskService.getTask(parseUserId(jwt), id);
    }

    @PostMapping("/parse-prompt")
    TaskPromptService.PromptPreviewResponse parsePrompt(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PromptTaskRequest request) {
        parseUserId(jwt);
        return promptService.parsePrompt(request.prompt());
    }

    @PostMapping("/from-prompt")
    ResponseEntity<TaskService.TaskResponse> createFromPrompt(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PromptTaskRequest request) {
        TaskService.TaskResponse created = promptService.createFromPrompt(
                parseUserId(jwt),
                request.prompt());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping
    ResponseEntity<TaskService.TaskResponse> createTask(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateTaskRequest request) {
        TaskService.TaskResponse created = taskService.createTask(
                parseUserId(jwt),
                new TaskService.CreateTaskCommand(
                        request.title(),
                        request.description(),
                        request.priority(),
                        request.category(),
                        request.dueDate(),
                        request.schedule(),
                        request.dueTime()));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    TaskService.TaskResponse replaceTask(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody ReplaceTaskRequest request) {
        return taskService.replaceTask(
                parseUserId(jwt),
                id,
                new TaskService.ReplaceTaskCommand(
                        request.title(),
                        request.description(),
                        request.priority(),
                        request.category(),
                        request.dueDate(),
                        request.schedule(),
                        request.dueTime(),
                        request.completed()));
    }

    @PatchMapping("/{id}")
    TaskService.TaskResponse patchTask(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody PatchTaskRequest request) {
        return taskService.patchTask(
                parseUserId(jwt),
                id,
                new TaskService.PatchTaskCommand(
                        request.title(),
                        request.description(),
                        request.priority(),
                        request.category(),
                        request.dueDate(),
                        request.schedule(),
                        request.dueTime(),
                        request.clearDueTime(),
                        request.completed()));
    }

    @PatchMapping("/{id}/toggle")
    TaskService.TaskResponse toggleTask(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        return taskService.toggleTask(parseUserId(jwt), id);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> deleteTask(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        taskService.deleteTask(parseUserId(jwt), id);
        return ResponseEntity.noContent().build();
    }

    static UUID parseUserId(Jwt jwt) {
        return JwtSubjectExtractor.extractUserId(jwt);
    }

    static TaskPriority parseOptionalPriority(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return TaskPriority.fromValue(raw);
    }

    static TaskCategory parseOptionalCategory(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return TaskCategory.fromValue(raw);
    }

    record PromptTaskRequest(
            @NotBlank(message = "Prompt is required.")
            @Size(max = 1000, message = "Prompt must not exceed 1000 characters.")
            String prompt) {
    }

    record CreateTaskRequest(
            @NotBlank(message = "Title is required.")
            @Size(max = 200, message = "Title must not exceed 200 characters.")
            String title,

            @Size(max = 1000, message = "Description must not exceed 1000 characters.")
            String description,

            TaskPriority priority,

            TaskCategory category,

            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate dueDate,

            TaskSchedule schedule,

            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
            LocalTime dueTime) {
    }

    record ReplaceTaskRequest(
            @NotBlank(message = "Title is required.")
            @Size(max = 200, message = "Title must not exceed 200 characters.")
            String title,

            @Size(max = 1000, message = "Description must not exceed 1000 characters.")
            String description,

            TaskPriority priority,

            TaskCategory category,

            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate dueDate,

            TaskSchedule schedule,

            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
            LocalTime dueTime,

            Boolean completed) {
    }

    record PatchTaskRequest(
            @Size(max = 200, message = "Title must not exceed 200 characters.")
            String title,

            @Size(max = 1000, message = "Description must not exceed 1000 characters.")
            String description,

            TaskPriority priority,

            TaskCategory category,

            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate dueDate,

            TaskSchedule schedule,

            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
            LocalTime dueTime,

            Boolean clearDueTime,

            Boolean completed) {
    }
}
