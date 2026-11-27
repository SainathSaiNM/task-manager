package com.taskmanager.service.query;

import com.taskmanager.model.Priority;
import com.taskmanager.model.Task;

import java.time.LocalDate;
import java.util.Locale;

/**
 * The built-in TaskFilter implementations, as small nested classes.
 * Each one does a single check.
 */
public final class Filters {

    private Filters() {
    }

    /** Tasks whose completed flag equals the given value. */
    public static final class CompletedFilter implements TaskFilter {
        private final boolean completed;

        public CompletedFilter(boolean completed) {
            this.completed = completed;
        }

        @Override
        public boolean matches(Task task) {
            return task.isCompleted() == completed;
        }
    }

    /** Tasks with the given priority. */
    public static final class PriorityFilter implements TaskFilter {
        private final Priority priority;

        public PriorityFilter(Priority priority) {
            this.priority = priority;
        }

        @Override
        public boolean matches(Task task) {
            return task.getPriority() == priority;
        }
    }

    /** Tasks due on or before the date. Tasks without a due date are excluded. */
    public static final class DueBeforeFilter implements TaskFilter {
        private final LocalDate date;

        public DueBeforeFilter(LocalDate date) {
            this.date = date;
        }

        @Override
        public boolean matches(Task task) {
            return task.getDueDate() != null && !task.getDueDate().isAfter(date);
        }
    }

    /** Tasks due on or after the date. Tasks without a due date are excluded. */
    public static final class DueAfterFilter implements TaskFilter {
        private final LocalDate date;

        public DueAfterFilter(LocalDate date) {
            this.date = date;
        }

        @Override
        public boolean matches(Task task) {
            return task.getDueDate() != null && !task.getDueDate().isBefore(date);
        }
    }

    /** Case-insensitive text search in title and description. */
    public static final class SearchFilter implements TaskFilter {
        private final String term;

        public SearchFilter(String term) {
            this.term = term.toLowerCase(Locale.ROOT);
        }

        @Override
        public boolean matches(Task task) {
            return task.getTitle().toLowerCase(Locale.ROOT).contains(term)
                    || task.getDescription().toLowerCase(Locale.ROOT).contains(term);
        }
    }

    /** Excludes subtasks. */
    public static final class TopLevelFilter implements TaskFilter {
        @Override
        public boolean matches(Task task) {
            return !task.isSubtask();
        }
    }
}
