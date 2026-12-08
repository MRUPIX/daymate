package com.daymate.backend.admin;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.daymate.backend.auth.AuthActionTokenRepository;
import com.daymate.backend.auth.AuthSession;
import com.daymate.backend.auth.AuthSessionRepository;
import com.daymate.backend.auth.UserAccount;
import com.daymate.backend.auth.UserAccountRepository;
import com.daymate.backend.auth.UserRole;
import com.daymate.backend.tasks.Task;
import com.daymate.backend.tasks.TaskCategory;
import com.daymate.backend.tasks.TaskPriority;
import com.daymate.backend.tasks.TaskRepository;

@Service
public class AdminService {

    private final UserAccountRepository userRepository;
    private final TaskRepository taskRepository;
    private final AuthSessionRepository sessionRepository;
    private final AuthActionTokenRepository actionTokenRepository;

    public AdminService(
            UserAccountRepository userRepository,
            TaskRepository taskRepository,
            AuthSessionRepository sessionRepository,
            AuthActionTokenRepository actionTokenRepository) {
        this.userRepository = userRepository;
        this.taskRepository = taskRepository;
        this.sessionRepository = sessionRepository;
        this.actionTokenRepository = actionTokenRepository;
    }

    @Transactional(readOnly = true)
    public OverviewResponse getOverview() {
        Instant now = Instant.now();
        LocalDate today = LocalDate.now();
        LocalTime nowTime = LocalTime.now();

        List<UserAccount> users = userRepository.findAllByOrderByCreatedAtDesc();
        List<Task> tasks = taskRepository.findAllByOrderByDueDateDescIdDesc();
        List<AuthSession> sessions = sessionRepository.findAllByOrderByLastUsedAtDesc();

        Map<UUID, UserAccount> usersById = users.stream()
                .collect(Collectors.toMap(UserAccount::getId, Function.identity()));
        Map<UUID, List<Task>> tasksByUser = tasks.stream()
                .collect(Collectors.groupingBy(Task::getUserId));
        Map<UUID, Long> activeSessionsByUser = sessions.stream()
                .filter(session -> session.isActiveAt(now))
                .collect(Collectors.groupingBy(AuthSession::getUserId, Collectors.counting()));

        long totalUsers = users.size();
        long activeUsers = users.stream().filter(UserAccount::isEnabled).count();
        long disabledUsers = totalUsers - activeUsers;
        long adminCount = users.stream().filter(user -> user.getRole() == UserRole.ADMIN).count();
        long recentCutoffUsers = users.stream()
                .filter(user -> user.getCreatedAt().isAfter(now.minus(Duration.ofDays(7))))
                .count();
        long activeSessions = sessions.stream().filter(session -> session.isActiveAt(now)).count();

        long totalTasks = tasks.size();
        long completedTasks = tasks.stream().filter(Task::isCompleted).count();
        long pendingTasks = totalTasks - completedTasks;
        long overdueTasks = tasks.stream().filter(task -> task.isOverdueAt(today, nowTime)).count();
        int completionRate = totalTasks == 0 ? 0 : (int) Math.round((completedTasks * 100.0) / totalTasks);

        List<AdminUserSummary> recentUsers = users.stream()
                .limit(5)
                .map(user -> toUserSummary(
                        user,
                        tasksByUser.getOrDefault(user.getId(), List.of()),
                        activeSessionsByUser.getOrDefault(user.getId(), 0L)))
                .toList();

        List<AdminTaskSummary> recentTasks = tasks.stream()
                .limit(5)
                .map(task -> toTaskSummary(task, usersById.get(task.getUserId()), today, nowTime))
                .toList();

        return new OverviewResponse(
                totalUsers,
                activeUsers,
                disabledUsers,
                adminCount,
                activeSessions,
                totalTasks,
                completedTasks,
                pendingTasks,
                overdueTasks,
                completionRate,
                recentCutoffUsers,
                recentUsers,
                recentTasks);
    }

    @Transactional(readOnly = true)
    public List<AdminUserSummary> listUsers(String search, String roleParam, String statusParam) {
        Instant now = Instant.now();
        String query = normalizeQuery(search);
        UserRole roleFilter = parseOptionalRole(roleParam);
        String statusFilter = normalizeFilterToken(statusParam);

        List<UserAccount> users = userRepository.findAllByOrderByCreatedAtDesc();
        Map<UUID, List<Task>> tasksByUser = taskRepository.findAllByOrderByDueDateDescIdDesc().stream()
                .collect(Collectors.groupingBy(Task::getUserId));
        Map<UUID, Long> activeSessionsByUser = sessionRepository.findAllByOrderByLastUsedAtDesc().stream()
                .filter(session -> session.isActiveAt(now))
                .collect(Collectors.groupingBy(AuthSession::getUserId, Collectors.counting()));

        return users.stream()
                .filter(user -> roleFilter == null || user.getRole() == roleFilter)
                .filter(user -> matchesUserStatus(user, statusFilter))
                .filter(user -> matchesUserQuery(user, query))
                .map(user -> toUserSummary(
                        user,
                        tasksByUser.getOrDefault(user.getId(), List.of()),
                        activeSessionsByUser.getOrDefault(user.getId(), 0L)))
                .toList();
    }

    @Transactional
    public AdminUserSummary updateUser(UUID actingAdminId, UUID targetUserId, UpdateUserCommand command) {
        UserAccount target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new AdminNotFoundException("user_not_found", "User account was not found."));

        boolean actingOnSelf = actingAdminId.equals(targetUserId);

        if (command.role() != null) {
            UserRole requestedRole = parseRequiredRole(command.role());
            if (actingOnSelf && requestedRole != UserRole.ADMIN) {
                throw new AdminActionException(
                        "cannot_modify_self",
                        "You cannot remove your own administrator privileges.");
            }
            if (target.getRole() == UserRole.ADMIN
                    && requestedRole != UserRole.ADMIN
                    && userRepository.countByRole(UserRole.ADMIN) <= 1) {
                throw new AdminActionException(
                        "last_admin_required",
                        "At least one administrator account must remain.");
            }
            target.updateRole(requestedRole);
        }

        if (command.enabled() != null) {
            boolean requestedEnabled = command.enabled();
            if (actingOnSelf && !requestedEnabled) {
                throw new AdminActionException(
                        "cannot_modify_self",
                        "You cannot disable your own administrator account.");
            }
            if (target.getRole() == UserRole.ADMIN
                    && !requestedEnabled
                    && userRepository.countByRole(UserRole.ADMIN) <= 1) {
                throw new AdminActionException(
                        "last_admin_required",
                        "At least one active administrator account must remain.");
            }
            target.setEnabled(requestedEnabled);
            if (!requestedEnabled) {
                sessionRepository.revokeAllForUser(targetUserId, Instant.now());
            }
        }

        if (Boolean.TRUE.equals(command.emailVerified())) {
            target.markEmailVerified(Instant.now());
        }

        UserAccount saved = userRepository.saveAndFlush(target);
        List<Task> userTasks = taskRepository.findAllByUserIdOrderByDueDateAscDueTimeAscIdAsc(targetUserId);
        Instant now = Instant.now();
        long activeSessions = sessionRepository.findAllByOrderByLastUsedAtDesc().stream()
                .filter(session -> session.getUserId().equals(targetUserId) && session.isActiveAt(now))
                .count();
        return toUserSummary(saved, userTasks, activeSessions);
    }

    @Transactional
    public void deleteUser(UUID actingAdminId, UUID targetUserId) {
        if (actingAdminId.equals(targetUserId)) {
            throw new AdminActionException(
                    "cannot_modify_self",
                    "You cannot delete your own administrator account.");
        }

        UserAccount target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new AdminNotFoundException("user_not_found", "User account was not found."));
        if (target.getRole() == UserRole.ADMIN && userRepository.countByRole(UserRole.ADMIN) <= 1) {
            throw new AdminActionException(
                    "last_admin_required",
                    "At least one administrator account must remain.");
        }

        taskRepository.deleteAllByUserId(targetUserId);
        sessionRepository.deleteAllByUserId(targetUserId);
        actionTokenRepository.deleteAllByUserId(targetUserId);
        userRepository.delete(target);
    }

    @Transactional(readOnly = true)
    public List<AdminTaskSummary> listTasks(
            String search,
            String priorityParam,
            String categoryParam,
            String statusParam) {
        LocalDate today = LocalDate.now();
        LocalTime nowTime = LocalTime.now();
        String query = normalizeQuery(search);
        TaskPriority priorityFilter = parseOptionalPriority(priorityParam);
        TaskCategory categoryFilter = parseOptionalCategory(categoryParam);
        String statusFilter = normalizeFilterToken(statusParam);

        Map<UUID, UserAccount> usersById = userRepository.findAll().stream()
                .collect(Collectors.toMap(UserAccount::getId, Function.identity()));

        return taskRepository.findAllByOrderByDueDateDescIdDesc().stream()
                .filter(task -> priorityFilter == null || task.getPriority() == priorityFilter)
                .filter(task -> categoryFilter == null || task.getCategory() == categoryFilter)
                .filter(task -> matchesTaskStatus(task, statusFilter, today, nowTime))
                .filter(task -> matchesTaskQuery(task, usersById.get(task.getUserId()), query))
                .map(task -> toTaskSummary(task, usersById.get(task.getUserId()), today, nowTime))
                .toList();
    }

    @Transactional
    public AdminTaskSummary toggleTask(Long taskId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new AdminNotFoundException("task_not_found", "Task was not found."));
        task.markCompleted(!task.isCompleted(), Instant.now());
        Task saved = taskRepository.saveAndFlush(task);
        UserAccount owner = userRepository.findById(saved.getUserId()).orElse(null);
        return toTaskSummary(saved, owner, LocalDate.now(), LocalTime.now());
    }

    @Transactional
    public void deleteTask(Long taskId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new AdminNotFoundException("task_not_found", "Task was not found."));
        taskRepository.delete(task);
    }

    @Transactional(readOnly = true)
    public List<AdminSessionSummary> listSessions(String statusParam, String search) {
        Instant now = Instant.now();
        String statusFilter = normalizeFilterToken(statusParam);
        String query = normalizeQuery(search);
        Map<UUID, UserAccount> usersById = userRepository.findAll().stream()
                .collect(Collectors.toMap(UserAccount::getId, Function.identity()));

        return sessionRepository.findAllByOrderByLastUsedAtDesc().stream()
                .filter(session -> !"active".equals(statusFilter) || session.isActiveAt(now))
                .filter(session -> matchesSessionQuery(usersById.get(session.getUserId()), query))
                .map(session -> toSessionSummary(session, usersById.get(session.getUserId()), now))
                .toList();
    }

    @Transactional
    public void revokeSession(UUID actingSessionId, UUID targetSessionId) {
        if (actingSessionId != null && actingSessionId.equals(targetSessionId)) {
            throw new AdminActionException(
                    "cannot_modify_self",
                    "Use logout to close your current active session.");
        }
        AuthSession session = sessionRepository.findById(targetSessionId)
                .orElseThrow(() -> new AdminNotFoundException("session_not_found", "Session was not found."));
        session.revoke(Instant.now());
        sessionRepository.saveAndFlush(session);
    }

    @Transactional
    public int revokeUserSessions(UUID actingAdminId, UUID targetUserId) {
        if (actingAdminId.equals(targetUserId)) {
            throw new AdminActionException(
                    "cannot_modify_self",
                    "Use logout to close your own active sessions.");
        }
        if (!userRepository.existsById(targetUserId)) {
            throw new AdminNotFoundException("user_not_found", "User account was not found.");
        }
        return sessionRepository.revokeAllForUser(targetUserId, Instant.now());
    }

    private AdminUserSummary toUserSummary(UserAccount user, List<Task> tasks, long activeSessionCount) {
        long completedTaskCount = tasks.stream().filter(Task::isCompleted).count();
        return new AdminUserSummary(
                user.getId(),
                user.getFullName(),
                user.getUsername(),
                user.getEmail(),
                user.getRole().name(),
                user.isEnabled(),
                user.isEmailVerified(),
                user.getCreatedAt(),
                tasks.size(),
                completedTaskCount,
                activeSessionCount);
    }

    private AdminTaskSummary toTaskSummary(Task task, UserAccount owner, LocalDate today, LocalTime nowTime) {
        String schedule = resolveSchedule(task.getDueDate(), today);
        return new AdminTaskSummary(
                task.getId(),
                task.getUserId(),
                owner != null ? owner.getFullName() : "—",
                owner != null ? owner.getUsername() : "—",
                owner != null ? owner.getEmail() : "—",
                task.getTitle(),
                task.getDescription(),
                task.getPriority().name().toLowerCase(Locale.ROOT),
                task.getCategory().name().toLowerCase(Locale.ROOT),
                task.getDueDate(),
                task.getDueTime(),
                schedule,
                task.isCompleted(),
                task.isOverdueAt(today, nowTime),
                task.getCreatedAt());
    }

    private AdminSessionSummary toSessionSummary(AuthSession session, UserAccount owner, Instant now) {
        return new AdminSessionSummary(
                session.getId(),
                session.getUserId(),
                owner != null ? owner.getFullName() : "—",
                owner != null ? owner.getUsername() : "—",
                owner != null ? owner.getEmail() : "—",
                session.isRememberMe(),
                session.getCreatedAt(),
                session.getLastUsedAt(),
                session.getExpiresAt(),
                session.getRevokedAt(),
                session.isActiveAt(now));
    }

    private String resolveSchedule(LocalDate dueDate, LocalDate today) {
        if (!dueDate.isAfter(today)) {
            return "today";
        }
        if (dueDate.equals(today.plusDays(1))) {
            return "tomorrow";
        }
        return "week";
    }

    private String normalizeQuery(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeFilterToken(String raw) {
        return raw == null ? "all" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private UserRole parseOptionalRole(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return parseRequiredRole(raw);
    }

    private UserRole parseRequiredRole(String raw) {
        try {
            return UserRole.fromValue(raw);
        } catch (IllegalArgumentException exception) {
            throw new AdminActionException("invalid_role", "Role must be USER or ADMIN.");
        }
    }

    private TaskPriority parseOptionalPriority(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            return TaskPriority.fromValue(raw);
        } catch (RuntimeException exception) {
            throw new AdminActionException("invalid_priority", "Priority filter is invalid.");
        }
    }

    private TaskCategory parseOptionalCategory(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            return TaskCategory.fromValue(raw);
        } catch (RuntimeException exception) {
            throw new AdminActionException("invalid_category", "Category filter is invalid.");
        }
    }

    private boolean matchesUserStatus(UserAccount user, String status) {
        return switch (status) {
            case "active", "enabled" -> user.isEnabled();
            case "disabled", "suspended" -> !user.isEnabled();
            case "verified" -> user.isEmailVerified();
            case "unverified" -> !user.isEmailVerified();
            default -> true;
        };
    }

    private boolean matchesUserQuery(UserAccount user, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String text = String.join(" ",
                user.getFullName(),
                user.getUsername() == null ? "" : user.getUsername(),
                user.getEmail()).toLowerCase(Locale.ROOT);
        return text.contains(query);
    }

    private boolean matchesTaskStatus(Task task, String status, LocalDate today, LocalTime nowTime) {
        return switch (status) {
            case "completed" -> task.isCompleted();
            case "pending" -> !task.isCompleted();
            case "overdue" -> task.isOverdueAt(today, nowTime);
            default -> true;
        };
    }

    private boolean matchesTaskQuery(Task task, UserAccount owner, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String text = String.join(" ",
                task.getTitle(),
                task.getDescription() == null ? "" : task.getDescription(),
                owner != null && owner.getUsername() != null ? owner.getUsername() : "",
                owner != null ? owner.getEmail() : "",
                owner != null ? owner.getFullName() : "").toLowerCase(Locale.ROOT);
        return text.contains(query);
    }

    private boolean matchesSessionQuery(UserAccount owner, String query) {
        if (query.isEmpty()) {
            return true;
        }
        if (owner == null) {
            return false;
        }
        String text = String.join(" ",
                owner.getFullName(),
                owner.getUsername() == null ? "" : owner.getUsername(),
                owner.getEmail()).toLowerCase(Locale.ROOT);
        return text.contains(query);
    }

    public record UpdateUserCommand(String role, Boolean enabled, Boolean emailVerified) {
    }

    public record OverviewResponse(
            long totalUsers,
            long activeUsers,
            long disabledUsers,
            long adminCount,
            long activeSessions,
            long totalTasks,
            long completedTasks,
            long pendingTasks,
            long overdueTasks,
            int completionRate,
            long recentUsersCount,
            List<AdminUserSummary> recentUsers,
            List<AdminTaskSummary> recentTasks) {
    }

    public record AdminUserSummary(
            UUID id,
            String fullName,
            String username,
            String email,
            String role,
            boolean enabled,
            boolean emailVerified,
            Instant createdAt,
            long taskCount,
            long completedTaskCount,
            long activeSessionCount) {
    }

    public record AdminTaskSummary(
            Long id,
            UUID userId,
            String ownerName,
            String ownerUsername,
            String ownerEmail,
            String title,
            String description,
            String priority,
            String category,
            LocalDate dueDate,
            @JsonFormat(pattern = "HH:mm")
            LocalTime dueTime,
            String schedule,
            boolean completed,
            boolean overdue,
            Instant createdAt) {
    }

    public record AdminSessionSummary(
            UUID id,
            UUID userId,
            String ownerName,
            String ownerUsername,
            String ownerEmail,
            boolean rememberMe,
            Instant createdAt,
            Instant lastUsedAt,
            Instant expiresAt,
            Instant revokedAt,
            boolean active) {
    }
}
