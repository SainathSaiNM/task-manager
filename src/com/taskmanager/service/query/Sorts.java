package com.taskmanager.service.query;

import com.taskmanager.model.Task;

import java.util.Comparator;

/** The built-in SortStrategy implementations. Ties are always broken by id, so order is stable. */
public final class Sorts {

    private Sorts() {
    }

    public static final class ById implements SortStrategy {
        @Override
        public String name() { return "id"; }

        @Override
        public Comparator<Task> comparator() {
            return Comparator.comparingInt(Task::getId);
        }
    }

    public static final class ByTitle implements SortStrategy {
        @Override
        public String name() { return "title"; }

        @Override
        public Comparator<Task> comparator() {
            return Comparator.comparing((Task t) -> t.getTitle().toLowerCase())
                    .thenComparingInt(Task::getId);
        }
    }

    /** Earliest due date first; tasks without a due date go last. */
    public static final class ByDueDate implements SortStrategy {
        @Override
        public String name() { return "dueDate"; }

        @Override
        public Comparator<Task> comparator() {
            return Comparator.comparing(Task::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingInt(Task::getId);
        }
    }

    /** LOW, MEDIUM, HIGH in ascending order (use descending for HIGH first). */
    public static final class ByPriority implements SortStrategy {
        @Override
        public String name() { return "priority"; }

        @Override
        public Comparator<Task> comparator() {
            return Comparator.comparing(Task::getPriority).thenComparingInt(Task::getId);
        }
    }
}
