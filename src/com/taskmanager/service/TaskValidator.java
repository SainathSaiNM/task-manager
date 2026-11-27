package com.taskmanager.service;

import com.taskmanager.exception.FieldIssue;
import com.taskmanager.exception.ValidationException;
import com.taskmanager.model.Priority;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskRequest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns a raw TaskRequest into a Task.Builder, or throws ValidationException
 * listing EVERY problem found (not just the first one).
 *
 * The same rules are applied to user input AND to LLM output ("never trust the model").
 */
public class TaskValidator {

    public static final Set<String> RECURRENCES = Set.of("DAILY", "WEEKLY", "MONTHLY", "YEARLY");

    public Task.Builder validate(TaskRequest request) {
        if (request == null) {
            throw new ValidationException("request", "must not be null");
        }

        List<FieldIssue> issues = new ArrayList<>();

        // title and description: required, not blank
        String title = request.getTitle();
        if (title == null || title.isBlank()) {
            issues.add(new FieldIssue("title", "must not be empty"));
        }
        String description = request.getDescription();
        if (description == null || description.isBlank()) {
            issues.add(new FieldIssue("description", "must not be empty"));
        }

        // completed: exactly "true" or "false"
        String completedText = request.getCompleted();
        boolean completed = false;
        if ("true".equals(completedText)) {
            completed = true;
        } else if (!"false".equals(completedText)) {
            issues.add(new FieldIssue("completed", "must be \"true\" or \"false\""));
        }

        // dueDate: optional, but must be a real YYYY-MM-DD date
        LocalDate dueDate = null;
        if (hasText(request.getDueDate())) {
            dueDate = DateValidator.parseStrict(request.getDueDate());
            if (dueDate == null) {
                issues.add(new FieldIssue("dueDate", "must be a real date in YYYY-MM-DD format"));
            }
        }

        // priority: optional, LOW / MEDIUM / HIGH (case-insensitive)
        Priority priority = null;
        if (hasText(request.getPriority())) {
            priority = parsePriority(request.getPriority());
            if (priority == null) {
                issues.add(new FieldIssue("priority", "must be one of LOW, MEDIUM, HIGH"));
            }
        }

        // recurrence: optional, DAILY / WEEKLY / MONTHLY / YEARLY (case-insensitive)
        String recurrence = null;
        if (hasText(request.getRecurrence())) {
            recurrence = request.getRecurrence().trim().toUpperCase(Locale.ROOT);
            if (!RECURRENCES.contains(recurrence)) {
                issues.add(new FieldIssue("recurrence", "must be one of DAILY, WEEKLY, MONTHLY, YEARLY"));
            }
        }

        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }

        return new Task.Builder(title.trim(), description.trim(), completed)
                .dueDate(dueDate)
                .priority(priority)
                .recurrence(recurrence);
    }

    private static Priority parsePriority(String text) {
        String value = text.trim().toUpperCase(Locale.ROOT);
        for (Priority p : Priority.values()) {
            if (p.name().equals(value)) {
                return p;
            }
        }
        return null;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
