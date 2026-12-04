package com.daymate.backend.tasks;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Task priority levels matching the database check constraint and frontend filter options.
 */
public enum TaskPriority {
    HIGH("high"),
    MEDIUM("medium"),
    LOW("low");

    private final String apiValue;

    TaskPriority(String apiValue) {
        this.apiValue = apiValue;
    }

    @JsonValue
    public String getApiValue() {
        return apiValue;
    }

    @JsonCreator
    public static TaskPriority fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (TaskPriority priority : values()) {
            if (priority.name().equals(normalized)) {
                return priority;
            }
        }
        throw new TaskValidationException(
                "priority",
                "Priority must be one of: high, medium, low.");
    }
}
