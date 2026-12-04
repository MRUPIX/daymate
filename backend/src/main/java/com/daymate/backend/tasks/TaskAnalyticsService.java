package com.daymate.backend.tasks;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskAnalyticsService {

    private static final int DEFAULT_GOAL_PERCENTAGE = 85;

    private final TaskRepository taskRepository;
    private final TaskService taskService;
    private final Clock clock;

    @Autowired
    public TaskAnalyticsService(TaskRepository taskRepository, TaskService taskService) {
        this(taskRepository, taskService, Clock.systemDefaultZone());
    }

    TaskAnalyticsService(TaskRepository taskRepository, TaskService taskService, Clock clock) {
        this.taskRepository = taskRepository;
        this.taskService = taskService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SummaryResponse getSummary(UUID userId, LocalDate targetDate) {
        LocalDate today = targetDate != null ? targetDate : LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        List<Task> allTasks = taskRepository.findAllByUserIdOrderByDueDateAscDueTimeAscIdAsc(userId);

        List<Task> todayTasks = allTasks.stream()
                .filter(task -> task.getDueDate().equals(today))
                .toList();
        int todayTotal = todayTasks.size();
        int todayCompleted = (int) todayTasks.stream().filter(Task::isCompleted).count();
        int todayPending = todayTotal - todayCompleted;
        int todayOverdue = (int) todayTasks.stream()
                .filter(task -> task.isOverdueAt(today, nowTime))
                .count();

        int overallTotal = allTasks.size();
        int overallCompleted = (int) allTasks.stream().filter(Task::isCompleted).count();
        int overallPending = overallTotal - overallCompleted;
        int overallOverdue = (int) allTasks.stream()
                .filter(task -> task.isOverdueAt(today, nowTime))
                .count();

        TaskService.TaskResponse nextTask = pickNextFocusTask(allTasks, today, nowTime);

        return new SummaryResponse(
                today,
                new TodaySummary(
                        todayTotal,
                        todayCompleted,
                        todayPending,
                        todayOverdue,
                        percentage(todayCompleted, todayTotal)),
                new OverallSummary(
                        overallTotal,
                        overallCompleted,
                        overallPending,
                        overallOverdue,
                        percentage(overallCompleted, overallTotal),
                        nextTask),
                buildCategoryBreakdown(allTasks),
                buildPriorityBreakdown(allTasks));
    }

    @Transactional(readOnly = true)
    public CalendarResponse getCalendar(
            UUID userId,
            LocalDate from,
            LocalDate to,
            TaskCategory category,
            String search) {
        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        LocalDate rangeStart = from != null ? from : today.withDayOfMonth(1);
        LocalDate rangeEnd = to != null ? to : rangeStart.withDayOfMonth(rangeStart.lengthOfMonth());

        if (rangeStart.isAfter(rangeEnd)) {
            throw new TaskValidationException("from", "'from' date must not be after 'to' date.");
        }

        List<Task> rangeTasks = taskRepository.findAllByUserIdAndDueDateBetweenOrderByDueDateAscDueTimeAscIdAsc(
                userId, rangeStart, rangeEnd);
        String query = TaskService.normalizeSearch(search);

        List<Task> filtered = rangeTasks.stream()
                .filter(task -> category == null || task.getCategory() == category)
                .filter(task -> TaskService.matchesSearch(task, query))
                .toList();

        int total = filtered.size();
        int completed = (int) filtered.stream().filter(Task::isCompleted).count();
        int pending = total - completed;

        Map<LocalDate, Long> countsByDate = new TreeMap<>();
        for (Task task : filtered) {
            countsByDate.merge(task.getDueDate(), 1L, Long::sum);
        }

        LocalDate busiestDate = null;
        int busiestCount = 0;
        for (Map.Entry<LocalDate, Long> entry : countsByDate.entrySet()) {
            if (entry.getValue() > busiestCount) {
                busiestCount = entry.getValue().intValue();
                busiestDate = entry.getKey();
            }
        }

        List<TaskService.TaskResponse> responses = filtered.stream()
                .map(task -> taskService.toResponse(task, today, nowTime))
                .toList();

        return new CalendarResponse(
                rangeStart,
                rangeEnd,
                total,
                completed,
                pending,
                percentage(completed, total),
                busiestDate,
                busiestCount,
                countsByDate,
                responses);
    }

    @Transactional(readOnly = true)
    public StatisticsResponse getStatistics(UUID userId, StatisticsPeriod period, String search) {
        LocalDate today = LocalDate.now(clock);
        StatisticsPeriod resolvedPeriod = period != null ? period : StatisticsPeriod.MONTH;
        DateRange currentRange = rangeForPeriod(resolvedPeriod, today);
        DateRange previousRange = previousRangeForPeriod(resolvedPeriod, currentRange);

        List<Task> allTasks = taskRepository.findAllByUserIdOrderByDueDateAscDueTimeAscIdAsc(userId);
        String query = TaskService.normalizeSearch(search);
        List<Task> analyzedTasks = allTasks.stream()
                .filter(task -> TaskService.matchesSearch(task, query))
                .toList();

        List<Task> currentTasks = tasksInRange(analyzedTasks, currentRange.start(), currentRange.end());
        List<Task> previousTasks = tasksInRange(analyzedTasks, previousRange.start(), previousRange.end());

        int totalCount = currentTasks.size();
        int completedCount = (int) currentTasks.stream().filter(Task::isCompleted).count();
        int completionRate = percentage(completedCount, totalCount);

        int previousCompleted = (int) previousTasks.stream().filter(Task::isCompleted).count();
        int previousRate = percentage(previousCompleted, previousTasks.size());
        int rateChange = completionRate - previousRate;
        int completedChange = completedCount - previousCompleted;

        Set<LocalDate> completedDates = currentTasks.stream()
                .filter(Task::isCompleted)
                .map(Task::getDueDate)
                .collect(Collectors.toSet());
        int activeDays = completedDates.size();
        StreakStats streaks = calculateStreaks(currentRange.start(), minDate(currentRange.end(), today), completedDates);

        List<TrendPoint> points = buildTrendPoints(resolvedPeriod, currentRange, currentTasks);

        return new StatisticsResponse(
                resolvedPeriod,
                currentRange.start(),
                currentRange.end(),
                totalCount,
                completedCount,
                completionRate,
                previousRate,
                rateChange,
                completedChange,
                activeDays,
                streaks.current(),
                streaks.best(),
                DEFAULT_GOAL_PERCENTAGE,
                points,
                buildCategoryBreakdown(analyzedTasks),
                buildPriorityBreakdown(analyzedTasks));
    }

    private TaskService.TaskResponse pickNextFocusTask(
            List<Task> tasks,
            LocalDate today,
            LocalTime nowTime) {
        return tasks.stream()
                .filter(task -> task.isOverdueAt(today, nowTime))
                .findFirst()
                .or(() -> tasks.stream()
                        .filter(task -> !task.isCompleted() && task.getPriority() == TaskPriority.HIGH)
                        .findFirst())
                .or(() -> tasks.stream()
                        .filter(task -> !task.isCompleted())
                        .findFirst())
                .map(task -> taskService.toResponse(task, today, nowTime))
                .orElse(null);
    }

    private List<CategoryBreakdownItem> buildCategoryBreakdown(List<Task> tasks) {
        int total = tasks.size();
        List<CategoryBreakdownItem> items = new ArrayList<>();
        for (TaskCategory category : TaskCategory.values()) {
            List<Task> categoryTasks = tasks.stream()
                    .filter(task -> task.getCategory() == category)
                    .toList();
            int count = categoryTasks.size();
            int completed = (int) categoryTasks.stream().filter(Task::isCompleted).count();
            items.add(new CategoryBreakdownItem(
                    category,
                    count,
                    completed,
                    percentage(count, total),
                    percentage(completed, count)));
        }
        return items;
    }

    private List<PriorityBreakdownItem> buildPriorityBreakdown(List<Task> tasks) {
        List<PriorityBreakdownItem> items = new ArrayList<>();
        for (TaskPriority priority : TaskPriority.values()) {
            List<Task> priorityTasks = tasks.stream()
                    .filter(task -> task.getPriority() == priority)
                    .toList();
            int count = priorityTasks.size();
            int completed = (int) priorityTasks.stream().filter(Task::isCompleted).count();
            items.add(new PriorityBreakdownItem(
                    priority,
                    count,
                    completed,
                    percentage(completed, count)));
        }
        return items;
    }

    private DateRange rangeForPeriod(StatisticsPeriod period, LocalDate today) {
        return switch (period) {
            case WEEK -> new DateRange(today.minusDays(6), today);
            case MONTH -> new DateRange(today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
            case YEAR -> new DateRange(today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear()));
        };
    }

    private DateRange previousRangeForPeriod(StatisticsPeriod period, DateRange current) {
        return switch (period) {
            case WEEK -> new DateRange(current.start().minusDays(7), current.start().minusDays(1));
            case MONTH -> {
                LocalDate prevMonthStart = current.start().minusMonths(1).withDayOfMonth(1);
                yield new DateRange(prevMonthStart, prevMonthStart.withDayOfMonth(prevMonthStart.lengthOfMonth()));
            }
            case YEAR -> {
                LocalDate prevYearStart = current.start().minusYears(1).withDayOfYear(1);
                yield new DateRange(prevYearStart, prevYearStart.withDayOfYear(prevYearStart.lengthOfYear()));
            }
        };
    }

    private List<TrendPoint> buildTrendPoints(
            StatisticsPeriod period,
            DateRange range,
            List<Task> tasks) {
        Map<LocalDate, List<Task>> tasksByDate = new LinkedHashMap<>();
        for (Task task : tasks) {
            tasksByDate.computeIfAbsent(task.getDueDate(), ignored -> new ArrayList<>()).add(task);
        }

        List<TrendPoint> points = new ArrayList<>();
        if (period == StatisticsPeriod.YEAR) {
            for (int month = 1; month <= 12; month++) {
                YearMonth ym = YearMonth.of(range.start().getYear(), month);
                LocalDate start = ym.atDay(1);
                LocalDate end = ym.atEndOfMonth();
                List<Task> bucket = tasksInRange(tasks, start, end);
                int total = bucket.size();
                int completed = (int) bucket.stream().filter(Task::isCompleted).count();
                points.add(new TrendPoint(start, end, String.valueOf(month), completed, total, percentage(completed, total)));
            }
            return points;
        }

        LocalDate cursor = range.start();
        while (!cursor.isAfter(range.end())) {
            List<Task> dayTasks = tasksByDate.getOrDefault(cursor, List.of());
            int total = dayTasks.size();
            int completed = (int) dayTasks.stream().filter(Task::isCompleted).count();
            points.add(new TrendPoint(
                    cursor,
                    cursor,
                    cursor.toString(),
                    completed,
                    total,
                    percentage(completed, total)));
            cursor = cursor.plusDays(1);
        }
        return points;
    }

    private StreakStats calculateStreaks(LocalDate start, LocalDate end, Set<LocalDate> activeDates) {
        if (end.isBefore(start)) {
            return new StreakStats(0, 0);
        }
        int best = 0;
        int running = 0;
        LocalDate cursor = start;
        while (!cursor.isAfter(end)) {
            if (activeDates.contains(cursor)) {
                running += 1;
                best = Math.max(best, running);
            } else {
                running = 0;
            }
            cursor = cursor.plusDays(1);
        }
        return new StreakStats(running, best);
    }

    private List<Task> tasksInRange(List<Task> tasks, LocalDate start, LocalDate end) {
        return tasks.stream()
                .filter(task -> !task.getDueDate().isBefore(start) && !task.getDueDate().isAfter(end))
                .toList();
    }

    private LocalDate minDate(LocalDate first, LocalDate second) {
        return first.isBefore(second) ? first : second;
    }

    private int percentage(int part, int whole) {
        if (whole <= 0) {
            return 0;
        }
        return (int) Math.round((part * 100.0) / whole);
    }

    public enum StatisticsPeriod {
        WEEK("week"),
        MONTH("month"),
        YEAR("year");

        private final String apiValue;

        StatisticsPeriod(String apiValue) {
            this.apiValue = apiValue;
        }

        @com.fasterxml.jackson.annotation.JsonValue
        public String getApiValue() {
            return apiValue;
        }

        static StatisticsPeriod fromParam(String raw) {
            if (raw == null || raw.isBlank()) {
                return MONTH;
            }
            String normalized = raw.trim().toUpperCase(Locale.ROOT);
            for (StatisticsPeriod period : values()) {
                if (period.name().equals(normalized)) {
                    return period;
                }
            }
            throw new TaskValidationException(
                    "period",
                    "Period must be one of: week, month, year.");
        }
    }

    private record DateRange(LocalDate start, LocalDate end) {
    }

    private record StreakStats(int current, int best) {
    }

    public record TodaySummary(
            int total,
            int completed,
            int pending,
            int overdue,
            int percentage) {
    }

    public record OverallSummary(
            int total,
            int completed,
            int pending,
            int overdue,
            int percentage,
            TaskService.TaskResponse nextTask) {
    }

    public record CategoryBreakdownItem(
            TaskCategory category,
            int total,
            int completed,
            int sharePercentage,
            int completionPercentage) {
    }

    public record PriorityBreakdownItem(
            TaskPriority priority,
            int total,
            int completed,
            int completionPercentage) {
    }

    public record SummaryResponse(
            LocalDate date,
            TodaySummary today,
            OverallSummary overall,
            List<CategoryBreakdownItem> byCategory,
            List<PriorityBreakdownItem> byPriority) {
    }

    public record CalendarResponse(
            LocalDate from,
            LocalDate to,
            int total,
            int completed,
            int pending,
            int completionPercentage,
            LocalDate busiestDate,
            int busiestCount,
            Map<LocalDate, Long> countsByDate,
            List<TaskService.TaskResponse> tasks) {
    }

    public record TrendPoint(
            LocalDate startDate,
            LocalDate endDate,
            String label,
            int completed,
            int total,
            int percentage) {
    }

    public record StatisticsResponse(
            StatisticsPeriod period,
            LocalDate from,
            LocalDate to,
            int totalCount,
            int completedCount,
            int completionRate,
            int previousRate,
            int rateChange,
            int completedChange,
            int activeDays,
            int currentStreak,
            int bestStreak,
            int goal,
            List<TrendPoint> points,
            List<CategoryBreakdownItem> categoryBreakdown,
            List<PriorityBreakdownItem> priorityBreakdown) {
    }
}
