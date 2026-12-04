package com.daymate.backend.tasks;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 1000;

    private final TaskRepository taskRepository;
    private final Clock clock;

    @Autowired
    public TaskService(TaskRepository taskRepository) {
        this(taskRepository, Clock.systemDefaultZone());
    }

    TaskService(TaskRepository taskRepository, Clock clock) {
        this.taskRepository = taskRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> listTasks(UUID userId, TaskFilter filter) {
        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        List<Task> tasks = loadTasksForFilter(userId, filter);
        String searchQuery = normalizeSearch(filter.search());

        return tasks.stream()
                .filter(task -> matchesScope(task, filter.scope(), today))
                .filter(task -> filter.priority() == null || task.getPriority() == filter.priority())
                .filter(task -> filter.category() == null || task.getCategory() == filter.category())
                .filter(task -> matchesSearch(task, searchQuery))
                .map(task -> toResponse(task, today, nowTime))
                .toList();
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(UUID userId, Long taskId) {
        Task task = findOwnedTask(userId, taskId);
        return toResponse(task, LocalDate.now(clock), LocalTime.now(clock));
    }

    @Transactional
    public TaskResponse createTask(UUID userId, CreateTaskCommand command) {
        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);

        String title = normalizeRequiredTitle(command.title());
        String description = normalizeOptionalDescription(command.description());
        TaskPriority priority = command.priority() != null ? command.priority() : TaskPriority.MEDIUM;
        TaskCategory category = command.category() != null ? command.category() : TaskCategory.WORK;
        LocalDate dueDate = resolveDueDate(command.dueDate(), command.schedule(), today);

        Task task = new Task(
                userId,
                title,
                description,
                priority,
                category,
                dueDate,
                command.dueTime());
        Task saved = taskRepository.save(task);
        return toResponse(saved, today, nowTime);
    }

    @Transactional
    public TaskResponse replaceTask(UUID userId, Long taskId, ReplaceTaskCommand command) {
        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        Task task = findOwnedTask(userId, taskId);

        String title = normalizeRequiredTitle(command.title());
        String description = normalizeOptionalDescription(command.description());
        TaskPriority priority = command.priority() != null ? command.priority() : TaskPriority.MEDIUM;
        TaskCategory category = command.category() != null ? command.category() : TaskCategory.WORK;
        LocalDate dueDate = resolveDueDate(command.dueDate(), command.schedule(), today);

        task.updateDetails(title, description, priority, category, dueDate, command.dueTime());
        if (command.completed() != null) {
            task.markCompleted(command.completed(), Instant.now(clock));
        }

        return toResponse(taskRepository.save(task), today, nowTime);
    }

    @Transactional
    public TaskResponse patchTask(UUID userId, Long taskId, PatchTaskCommand command) {
        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        Task task = findOwnedTask(userId, taskId);

        String title = command.title() != null
                ? normalizeRequiredTitle(command.title())
                : task.getTitle();
        String description = command.description() != null
                ? normalizeOptionalDescription(command.description())
                : task.getDescription();
        TaskPriority priority = command.priority() != null
                ? command.priority()
                : task.getPriority();
        TaskCategory category = command.category() != null
                ? command.category()
                : task.getCategory();
        LocalDate dueDate = (command.dueDate() != null || command.schedule() != null)
                ? resolveDueDate(command.dueDate(), command.schedule(), today)
                : task.getDueDate();
        LocalTime dueTime = Boolean.TRUE.equals(command.clearDueTime())
                ? null
                : (command.dueTime() != null ? command.dueTime() : task.getDueTime());

        task.updateDetails(title, description, priority, category, dueDate, dueTime);
        if (command.completed() != null) {
            task.markCompleted(command.completed(), Instant.now(clock));
        }

        return toResponse(taskRepository.save(task), today, nowTime);
    }

    @Transactional
    public TaskResponse toggleTask(UUID userId, Long taskId) {
        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        Task task = findOwnedTask(userId, taskId);
        task.markCompleted(!task.isCompleted(), Instant.now(clock));
        return toResponse(taskRepository.save(task), today, nowTime);
    }

    @Transactional
    public void deleteTask(UUID userId, Long taskId) {
        Task task = findOwnedTask(userId, taskId);
        taskRepository.delete(task);
    }

    Task findOwnedTask(UUID userId, Long taskId) {
        return taskRepository.findByIdAndUserId(taskId, userId)
                .orElseThrow(TaskNotFoundException::new);
    }

    TaskResponse toResponse(Task task, LocalDate today, LocalTime nowTime) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getPriority(),
                task.getCategory(),
                task.getDueDate(),
                task.getDueTime(),
                TaskSchedule.fromDueDate(task.getDueDate(), today),
                task.isCompleted(),
                task.isOverdueAt(today, nowTime),
                task.getCompletedAt(),
                task.getCreatedAt(),
                task.getUpdatedAt());
    }

    private List<Task> loadTasksForFilter(UUID userId, TaskFilter filter) {
        if (filter.date() != null) {
            return taskRepository.findAllByUserIdAndDueDateBetweenOrderByDueDateAscDueTimeAscIdAsc(
                    userId, filter.date(), filter.date());
        }
        if (filter.from() != null || filter.to() != null) {
            if (filter.from() == null || filter.to() == null) {
                throw new TaskValidationException(
                        "from",
                        "Both 'from' and 'to' dates must be provided together.");
            }
            if (filter.from().isAfter(filter.to())) {
                throw new TaskValidationException(
                        "from",
                        "'from' date must not be after 'to' date.");
            }
            return taskRepository.findAllByUserIdAndDueDateBetweenOrderByDueDateAscDueTimeAscIdAsc(
                    userId, filter.from(), filter.to());
        }
        return taskRepository.findAllByUserIdOrderByDueDateAscDueTimeAscIdAsc(userId);
    }

    private boolean matchesScope(Task task, TaskScope scope, LocalDate today) {
        if (scope == null || scope == TaskScope.ALL) {
            return true;
        }
        return switch (scope) {
            case ALL -> true;
            case TODAY -> task.getDueDate().equals(today);
            case UPCOMING -> !task.getDueDate().equals(today) && !task.isCompleted();
            case COMPLETED -> task.isCompleted();
        };
    }

    private boolean matchesSearch(Task task, String query) {
        if (query == null) {
            return true;
        }
        String title = task.getTitle().toLowerCase(Locale.ROOT);
        if (title.contains(query)) {
            return true;
        }
        return task.getDescription() != null
                && task.getDescription().toLowerCase(Locale.ROOT).contains(query);
    }

    private String normalizeSearch(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return search.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeRequiredTitle(String rawTitle) {
        String trimmed = rawTitle == null ? "" : rawTitle.trim();
        if (trimmed.isEmpty()) {
            throw new TaskValidationException("title", "Title is required.");
        }
        if (trimmed.length() > MAX_TITLE_LENGTH) {
            throw new TaskValidationException(
                    "title",
                    "Title must not exceed 200 characters.");
        }
        return trimmed;
    }

    private String normalizeOptionalDescription(String rawDescription) {
        if (rawDescription == null) {
            return null;
        }
        String trimmed = rawDescription.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw new TaskValidationException(
                    "description",
                    "Description must not exceed 1000 characters.");
        }
        return trimmed;
    }

    private LocalDate resolveDueDate(LocalDate explicitDueDate, TaskSchedule schedule, LocalDate today) {
        if (explicitDueDate != null) {
            return explicitDueDate;
        }
        if (schedule != null) {
            return schedule.resolveDueDate(today);
        }
        return today;
    }

    public enum TaskScope {
        ALL,
        TODAY,
        UPCOMING,
        COMPLETED;

        static TaskScope fromParam(String raw) {
            if (raw == null || raw.isBlank()) {
                return ALL;
            }
            String normalized = raw.trim().toUpperCase(Locale.ROOT);
            for (TaskScope scope : values()) {
                if (scope.name().equals(normalized)) {
                    return scope;
                }
            }
            throw new TaskValidationException(
                    "scope",
                    "Scope must be one of: all, today, upcoming, completed.");
        }
    }

    public record TaskFilter(
            TaskScope scope,
            TaskPriority priority,
            TaskCategory category,
            String search,
            LocalDate date,
            LocalDate from,
            LocalDate to) {
    }

    public record CreateTaskCommand(
            String title,
            String description,
            TaskPriority priority,
            TaskCategory category,
            LocalDate dueDate,
            TaskSchedule schedule,
            LocalTime dueTime) {
    }

    public record ReplaceTaskCommand(
            String title,
            String description,
            TaskPriority priority,
            TaskCategory category,
            LocalDate dueDate,
            TaskSchedule schedule,
            LocalTime dueTime,
            Boolean completed) {
    }

    public record PatchTaskCommand(
            String title,
            String description,
            TaskPriority priority,
            TaskCategory category,
            LocalDate dueDate,
            TaskSchedule schedule,
            LocalTime dueTime,
            Boolean clearDueTime,
            Boolean completed) {
    }

    public record TaskResponse(
            Long id,
            String title,
            String description,
            TaskPriority priority,
            TaskCategory category,
            LocalDate dueDate,
            @JsonFormat(pattern = "HH:mm") LocalTime dueTime,
            TaskSchedule schedule,
            boolean completed,
            boolean overdue,
            Instant completedAt,
            Instant createdAt,
            Instant updatedAt) {
    }
}
