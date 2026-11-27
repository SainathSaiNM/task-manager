package com.taskmanager.service.query;

import com.taskmanager.exception.FieldIssue;
import com.taskmanager.exception.ValidationException;
import com.taskmanager.model.Priority;
import com.taskmanager.model.Task;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Filtering + search + sorting + pagination in one immutable object, built with a Builder
 * because every field is optional:
 *
 *   TaskQuery.builder()
 *            .completed(false)
 *            .priority(Priority.HIGH)
 *            .search("rent")
 *            .sortBy(new Sorts.ByDueDate())
 *            .page(1).size(5)
 *            .build();
 */
public final class TaskQuery {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_SIZE = 100;

    private final List<TaskFilter> filters;
    private final SortStrategy sort;
    private final boolean descending;
    private final int page;
    private final int size;

    private TaskQuery(Builder builder) {
        this.filters = List.copyOf(builder.filters);
        this.sort = builder.sort;
        this.descending = builder.descending;
        this.page = builder.page;
        this.size = builder.size;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** A query with no filters: first page, sorted by id. */
    public static TaskQuery all() {
        return new Builder().build();
    }

    public SortStrategy getSort() { return sort; }
    public boolean isDescending() { return descending; }
    public int getPage() { return page; }
    public int getSize() { return size; }

    /** Applies filters, then sorting, then pagination. A page past the end returns an empty list. */
    public PageResult<Task> apply(List<Task> tasks) {
        validate();

        List<Task> matching = new ArrayList<>();
        for (Task task : tasks) {
            if (matchesAll(task)) {
                matching.add(task);
            }
        }

        Comparator<Task> comparator = sort.comparator();
        matching.sort(descending ? comparator.reversed() : comparator);

        int from = (page - 1) * size;
        List<Task> pageItems = (from >= matching.size())
                ? List.of()
                : matching.subList(from, Math.min(from + size, matching.size()));
        return new PageResult<>(pageItems, page, size, matching.size());
    }

    private boolean matchesAll(Task task) {
        for (TaskFilter filter : filters) {
            if (!filter.matches(task)) {
                return false;
            }
        }
        return true;
    }

    private void validate() {
        List<FieldIssue> issues = new ArrayList<>();
        if (page < 1) {
            issues.add(new FieldIssue("page", "must be 1 or greater"));
        }
        if (size < 1 || size > MAX_SIZE) {
            issues.add(new FieldIssue("size", "must be between 1 and " + MAX_SIZE));
        }
        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }
    }

    // ======================================================================

    public static final class Builder {

        private final List<TaskFilter> filters = new ArrayList<>();
        private SortStrategy sort = new Sorts.ById();
        private boolean descending = false;
        private int page = DEFAULT_PAGE;
        private int size = DEFAULT_SIZE;

        private Builder() {
        }

        /** Add any TaskFilter, including new ones written later. */
        public Builder filter(TaskFilter filter) {
            if (filter != null) {
                filters.add(filter);
            }
            return this;
        }

        // Convenience methods for the built-in filters:

        public Builder completed(boolean completed) {
            return filter(new Filters.CompletedFilter(completed));
        }

        public Builder priority(Priority priority) {
            return filter(new Filters.PriorityFilter(priority));
        }

        public Builder dueBefore(LocalDate date) {
            return filter(new Filters.DueBeforeFilter(date));
        }

        public Builder dueAfter(LocalDate date) {
            return filter(new Filters.DueAfterFilter(date));
        }

        public Builder search(String term) {
            return (term == null || term.isBlank()) ? this : filter(new Filters.SearchFilter(term.trim()));
        }

        public Builder topLevelOnly() {
            return filter(new Filters.TopLevelFilter());
        }

        public Builder sortBy(SortStrategy sort) {
            this.sort = (sort == null) ? new Sorts.ById() : sort;
            return this;
        }

        public Builder descending() {
            this.descending = true;
            return this;
        }

        public Builder page(int page) {
            this.page = page;
            return this;
        }

        public Builder size(int size) {
            this.size = size;
            return this;
        }

        public TaskQuery build() {
            return new TaskQuery(this);
        }
    }
}
