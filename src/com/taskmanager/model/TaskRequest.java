package com.taskmanager.model;

/**
 * Raw input from the caller, like the JSON body of an HTTP request.
 *
 * Every field is a String on purpose: the caller might send "yes" for completed
 * or "2026-02-30" for dueDate. The service layer decides what is acceptable.
 * Any field may be null, meaning "not provided".
 */
public class TaskRequest {

    private final String title;
    private final String description;
    private final String completed;
    private final String dueDate;
    private final String priority;
    private final String recurrence;

    public TaskRequest(String title, String description, String completed,
                       String dueDate, String priority) {
        this(title, description, completed, dueDate, priority, null);
    }

    public TaskRequest(String title, String description, String completed,
                       String dueDate, String priority, String recurrence) {
        this.title = title;
        this.description = description;
        this.completed = completed;
        this.dueDate = dueDate;
        this.priority = priority;
        this.recurrence = recurrence;
    }

    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getCompleted() { return completed; }
    public String getDueDate() { return dueDate; }
    public String getPriority() { return priority; }
    public String getRecurrence() { return recurrence; }

    /**
     * All field values joined into one String. Used by idempotency to detect
     * "same key, different request". "\u0000" marks a null so that a null and
     * the text "null" never produce the same fingerprint.
     */
    public String fingerprint() {
        return String.join("|", mark(title), mark(description), mark(completed),
                mark(dueDate), mark(priority), mark(recurrence));
    }

    private static String mark(String value) {
        return value == null ? "\u0000" : value;
    }

    @Override
    public String toString() {
        return "TaskRequest{title=" + title + ", description=" + description
                + ", completed=" + completed + ", dueDate=" + dueDate
                + ", priority=" + priority + ", recurrence=" + recurrence + "}";
    }
}
