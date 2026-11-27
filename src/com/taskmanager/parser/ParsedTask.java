package com.taskmanager.parser;

/**
 * What a TaskParser extracted from plain English. Values are raw Strings and are
 * NOT trusted: the service converts this into a TaskRequest and validates it.
 */
public final class ParsedTask {

    private final String title;
    private final String description;
    private final String dueDate;     // YYYY-MM-DD or null
    private final String recurrence;  // DAILY / WEEKLY / MONTHLY / YEARLY or null

    public ParsedTask(String title, String description, String dueDate, String recurrence) {
        this.title = title;
        this.description = description;
        this.dueDate = dueDate;
        this.recurrence = recurrence;
    }

    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getDueDate() { return dueDate; }
    public String getRecurrence() { return recurrence; }

    @Override
    public String toString() {
        return "ParsedTask{title=" + title + ", description=" + description
                + ", dueDate=" + dueDate + ", recurrence=" + recurrence + "}";
    }
}
