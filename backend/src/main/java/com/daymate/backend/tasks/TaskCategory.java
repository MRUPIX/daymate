package com.daymate.backend.tasks;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Task categories matching the database check constraint and frontend lists.
 */
public enum TaskCategory {
    WORK("work"),
    PERSONAL("personal"),
    HEALTH("health");

    private final String apiValue;

    TaskCategory(String apiValue) {
        this.apiValue = apiValue;
    }

    @JsonValue
    public String getApiValue() {
        return apiValue;
    }

    @JsonCreator
    public static TaskCategory fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (TaskCategory category : values()) {
            if (category.name().equals(normalized)) {
                return category;
            }
        }
        throw new TaskValidationException(
                "category",
                "Category must be one of: work, personal, health.");
    }
}
