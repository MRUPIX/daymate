package com.daymate.backend.tasks;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class TaskPromptService {

    private static final Logger log = LoggerFactory.getLogger(TaskPromptService.class);

    private final TaskPromptParser promptParser;
    private final TaskService taskService;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final boolean aiEnabled;
    private final String aiApiKey;
    private final String aiBaseUrl;
    private final String aiModel;
    private final Duration aiTimeout;
    private final HttpClient httpClient;

    @Autowired
    public TaskPromptService(
            TaskPromptParser promptParser,
            TaskService taskService,
            ObjectMapper objectMapper,
            @Value("${app.ai.prompt.enabled:false}") boolean aiEnabled,
            @Value("${app.ai.prompt.api-key:}") String aiApiKey,
            @Value("${app.ai.prompt.base-url:https://api.openai.com/v1}") String aiBaseUrl,
            @Value("${app.ai.prompt.model:gpt-4o-mini}") String aiModel,
            @Value("${app.ai.prompt.timeout:PT8S}") Duration aiTimeout) {
        this.promptParser = promptParser;
        this.taskService = taskService;
        this.objectMapper = objectMapper;
        this.clock = Clock.systemDefaultZone();
        this.aiEnabled = aiEnabled;
        this.aiApiKey = aiApiKey == null ? "" : aiApiKey.trim();
        this.aiBaseUrl = aiBaseUrl == null ? "https://api.openai.com/v1" : aiBaseUrl.trim().replaceAll("/+$", "");
        this.aiModel = aiModel == null ? "gpt-4o-mini" : aiModel.trim();
        this.aiTimeout = aiTimeout != null && !aiTimeout.isNegative() ? aiTimeout : Duration.ofSeconds(8);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(this.aiTimeout)
                .build();
    }

    public PromptPreviewResponse parsePrompt(String rawPrompt) {
        if (rawPrompt == null || rawPrompt.trim().isEmpty()) {
            throw new TaskValidationException("prompt", "متن پرامپت را وارد کنید.");
        }

        LocalDate today = LocalDate.now(clock);
        TaskPromptParser.ParsedTaskPrompt ruleDraft = promptParser.parse(rawPrompt, today);

        if (aiEnabled && !aiApiKey.isEmpty()) {
            Optional<PromptPreviewResponse> aiDraft = tryParseWithAi(rawPrompt.trim(), today, ruleDraft);
            if (aiDraft.isPresent()) {
                return aiDraft.get();
            }
        }

        return toPreviewResponse(ruleDraft, "rules");
    }

    @Transactional
    public TaskService.TaskResponse createFromPrompt(UUID userId, String rawPrompt) {
        PromptPreviewResponse draft = parsePrompt(rawPrompt);
        return taskService.createTask(
                userId,
                new TaskService.CreateTaskCommand(
                        draft.title(),
                        draft.description(),
                        draft.priority(),
                        draft.category(),
                        draft.dueDate(),
                        draft.schedule(),
                        draft.dueTime()));
    }

    private Optional<PromptPreviewResponse> tryParseWithAi(
            String prompt,
            LocalDate today,
            TaskPromptParser.ParsedTaskPrompt fallback) {
        try {
            String systemPrompt = """
                    Extract a task from the user's Persian or English prompt.
                    Today is %s (%s).
                    Reply strictly with a single JSON object containing keys:
                    title (concise string), description (string), priority (HIGH|MEDIUM|LOW),
                    category (WORK|PERSONAL|HEALTH), dueDate (YYYY-MM-DD), dueTime (HH:mm or null).
                    """.formatted(today, today.getDayOfWeek());

            String body = objectMapper.writeValueAsString(Map.of(
                    "model", aiModel,
                    "temperature", 0.1,
                    "response_format", Map.of("type", "json_object"),
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", prompt))));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(aiBaseUrl + "/chat/completions"))
                    .timeout(aiTimeout)
                    .header("Authorization", "Bearer " + aiApiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("AI prompt endpoint returned HTTP {}; falling back to rule parser.", response.statusCode());
                return Optional.empty();
            }

            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asString("");
            if (content.isBlank()) {
                return Optional.empty();
            }
            JsonNode parsed = objectMapper.readTree(content);

            String title = parsed.path("title").asString("").trim();
            if (title.isEmpty()) {
                title = fallback.title();
            }
            String description = parsed.path("description").asString("").trim();
            if (description.isEmpty()) {
                description = fallback.description();
            }

            TaskPriority priority = parseEnumOrFallback(
                    parsed.path("priority").asString(null), TaskPriority::fromValue, fallback.priority());
            TaskCategory category = parseEnumOrFallback(
                    parsed.path("category").asString(null), TaskCategory::fromValue, fallback.category());
            LocalDate dueDate = parseDateOrFallback(parsed.path("dueDate").asString(null), fallback.dueDate());
            LocalTime dueTime = parseTimeOrFallback(parsed.path("dueTime").asString(null), fallback.dueTime());
            TaskSchedule schedule = !dueDate.isAfter(today)
                    ? TaskSchedule.TODAY
                    : dueDate.equals(today.plusDays(1)) ? TaskSchedule.TOMORROW : TaskSchedule.WEEK;

            return Optional.of(new PromptPreviewResponse(
                    title,
                    description,
                    priority,
                    category,
                    dueDate,
                    dueTime,
                    schedule,
                    "ai"));
        } catch (Exception exception) {
            log.warn("AI prompt parsing failed ({}); falling back to rule parser.", exception.getMessage());
            return Optional.empty();
        }
    }

    private <E> E parseEnumOrFallback(String raw, java.util.function.Function<String, E> parser, E fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return parser.apply(raw);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private LocalDate parseDateOrFallback(String raw, LocalDate fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private LocalTime parseTimeOrFallback(String raw, LocalTime fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return LocalTime.parse(raw.trim());
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private PromptPreviewResponse toPreviewResponse(TaskPromptParser.ParsedTaskPrompt draft, String source) {
        return new PromptPreviewResponse(
                draft.title(),
                draft.description(),
                draft.priority(),
                draft.category(),
                draft.dueDate(),
                draft.dueTime(),
                TaskSchedule.fromValue(draft.schedule()),
                source);
    }

    public record PromptPreviewResponse(
            String title,
            String description,
            TaskPriority priority,
            TaskCategory category,
            LocalDate dueDate,
            @JsonFormat(pattern = "HH:mm")
            LocalTime dueTime,
            TaskSchedule schedule,
            String parserSource) {
    }
}
