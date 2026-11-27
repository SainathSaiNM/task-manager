package com.taskmanager.model;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An immutable task.
 *
 * - Every field is private final and there are no setters, so a Task never
 *   changes after it is created. To "change" a task we build a new one.
 * - The constructor is private: the only way to create a Task is the Builder.
 */
public final class Task {

    private final int id;              // 0 means "not saved yet"
    private final String title;        // required
    private final String description;  // required
    private final boolean completed;   // required
    private final LocalDate dueDate;   // optional (null = no due date)
    private final Priority priority;   // optional (defaults to MEDIUM)
    private final Integer parentId;    // optional (null = top-level task)
    private final String recurrence;   // optional: DAILY, WEEKLY, MONTHLY, YEARLY

    private Task(Builder builder) {
        this.id = builder.id;
        this.title = builder.title;
        this.description = builder.description;
        this.completed = builder.completed;
        this.dueDate = builder.dueDate;
        this.priority = builder.priority;
        this.parentId = builder.parentId;
        this.recurrence = builder.recurrence;
    }

    // ---------- Getters (no setters) ----------

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public boolean isCompleted() { return completed; }
    public LocalDate getDueDate() { return dueDate; }
    public Priority getPriority() { return priority; }
    public Integer getParentId() { return parentId; }
    public String getRecurrence() { return recurrence; }

    public boolean isSubtask() { return parentId != null; }

    // ---------- Copies: return a modified COPY, never modify this object ----------

    /** Used by the repository to assign an id when the task is first saved. */
    public Task withId(int newId) {
        return copy(title, description, completed).id(newId).build();
    }

    /** Used by completeTask. */
    public Task withCompleted(boolean newCompleted) {
        return copy(title, description, newCompleted).build();
    }

    private Builder copy(String newTitle, String newDescription, boolean newCompleted) {
        return new Builder(newTitle, newDescription, newCompleted)
                .id(id)
                .dueDate(dueDate)
                .priority(priority)
                .parentId(parentId)
                .recurrence(recurrence);
    }

    /** JSON-style view used by ApiResponse. LinkedHashMap keeps the field order. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("title", title);
        map.put("description", description);
        map.put("completed", completed);
        map.put("dueDate", dueDate == null ? null : dueDate.toString());
        map.put("priority", priority.name());
        map.put("parentId", parentId);
        map.put("recurrence", recurrence);
        return map;
    }

    @Override
    public String toString() {
        return "Task" + toMap();
    }

    // ======================================================================
    // Builder
    // ======================================================================

    /**
     * Required fields go into the constructor; optional ones are chained:
     *
     *   new Task.Builder("Pay rent", "Transfer to landlord", false)
     *           .priority(Priority.HIGH)
     *           .dueDate(LocalDate.of(2026, 12, 1))
     *           .build();
     *
     * It is static because it must be usable before any Task exists.
     */
    public static final class Builder {

        // required
        private final String title;
        private final String description;
        private final boolean completed;

        // optional, with defaults
        private int id = 0;
        private LocalDate dueDate = null;
        private Priority priority = Priority.MEDIUM;
        private Integer parentId = null;
        private String recurrence = null;

        public Builder(String title, String description, boolean completed) {
            // The Builder guards the object's basic invariants. User-facing
            // validation (blank text, bad dates...) lives in TaskValidator.
            if (title == null || description == null) {
                throw new IllegalArgumentException("title and description are required");
            }
            this.title = title;
            this.description = description;
            this.completed = completed;
        }

        public Builder id(int id) { this.id = id; return this; }
        public Builder dueDate(LocalDate dueDate) { this.dueDate = dueDate; return this; }
        public Builder parentId(Integer parentId) { this.parentId = parentId; return this; }
        public Builder recurrence(String recurrence) { this.recurrence = recurrence; return this; }

        public Builder priority(Priority priority) {
            this.priority = (priority == null) ? Priority.MEDIUM : priority;
            return this;
        }

        public Task build() {
            return new Task(this);
        }
    }
}
