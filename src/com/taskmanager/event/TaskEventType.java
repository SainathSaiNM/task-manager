package com.taskmanager.event;

/** Names of the events TaskService publishes. */
public final class TaskEventType {

    public static final String CREATED = "CREATED";
    public static final String UPDATED = "UPDATED";
    public static final String COMPLETED = "COMPLETED";
    public static final String DELETED = "DELETED";

    private TaskEventType() {
    }
}
