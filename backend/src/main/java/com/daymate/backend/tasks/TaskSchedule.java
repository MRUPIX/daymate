package com.daymate.backend.tasks;

import java.time.LocalDate;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Planning bucket derived from a task's due date relative to the current day.
 */
public enum TaskSchedule {
    TODAY("today"),
    TOMORROW("tomorrow"),
    WEEK("week");

    private final String apiValue;

    TaskSchedule(String apiValue) {
        this.apiValue = apiValue;
    }

    @JsonValue
    public String getApiValue() {
        return apiValue;
    }

    public LocalDate resolveDueDate(LocalDate today) {
        return switch (this) {
            case TODAY -> today;
            case TOMORROW -> today.plusDays(1);
            case WEEK -> today.plusDays(2);
        };
    }

    public static TaskSchedule fromDueDate(LocalDate dueDate, LocalDate today) {
        if (dueDate.equals(today)) {
            return TODAY;
        }
        if (dueDate.equals(today.plusDays(1))) {
            return TOMORROW;
        }
        return WEEK;
    }

    @JsonCreator
    public static TaskSchedule fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (TaskSchedule schedule : values()) {
            if (schedule.name().equals(normalized)) {
                return schedule;
            }
        }
        throw new TaskValidationException(
                "schedule",
                "Schedule must be one of: today, tomorrow, week.");
    }
}
