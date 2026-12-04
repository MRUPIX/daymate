package com.daymate.backend.tasks;

public class TaskNotFoundException extends RuntimeException {

    public TaskNotFoundException() {
        super("The requested task was not found.");
    }
}
