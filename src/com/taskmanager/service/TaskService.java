package com.taskmanager.service;

import com.taskmanager.event.TaskEventListener;
import com.taskmanager.event.TaskEventType;
import com.taskmanager.exception.ApiException;
import com.taskmanager.exception.BadGatewayException;
import com.taskmanager.exception.FieldIssue;
import com.taskmanager.exception.NotFoundException;
import com.taskmanager.exception.ValidationException;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskRequest;
import com.taskmanager.parser.BreakdownStrategy;
import com.taskmanager.parser.ParsedTask;
import com.taskmanager.parser.TaskParser;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.service.query.PageResult;
import com.taskmanager.service.query.TaskQuery;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Business logic. Knows nothing about status codes or JSON (that is TaskApi's job).
 *
 * Every collaborator arrives through the constructor as an INTERFACE
 * (TaskRepository, TaskParser, BreakdownStrategy): Dependency Inversion.
 * The service is also the Observer "subject": it notifies listeners after each change.
 */
public class TaskService {

    private final TaskRepository repository;
    private final TaskParser parser;
    private final BreakdownStrategy breakdownStrategy;
    private final TaskValidator validator = new TaskValidator();
    private final Clock clock;
    private final List<TaskEventListener> listeners = new CopyOnWriteArrayList<>();

    public TaskService(TaskRepository repository, TaskParser parser, BreakdownStrategy breakdownStrategy) {
        this(repository, parser, breakdownStrategy, Clock.systemDefaultZone());
    }

    /** The Clock lets tests fix "today" so relative dates are predictable. */
    public TaskService(TaskRepository repository, TaskParser parser,
                       BreakdownStrategy breakdownStrategy, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.parser = Objects.requireNonNull(parser, "parser");
        this.breakdownStrategy = Objects.requireNonNull(breakdownStrategy, "breakdownStrategy");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    // ------------------------------------------------------------- listeners

    public void addListener(TaskEventListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(TaskEventListener listener) {
        listeners.remove(listener);
    }

    private void publish(String eventType, Task task) {
        for (TaskEventListener listener : listeners) {
            try {
                listener.onEvent(eventType, task);
            } catch (RuntimeException e) {
                // a broken listener must never break the operation itself
                System.err.println("Listener failed: " + e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ CRUD

    public Task createTask(TaskRequest request) {
        Task saved = repository.save(validator.validate(request).build());
        publish(TaskEventType.CREATED, saved);
        return saved;
    }

    public Task getTask(int id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Task " + id + " not found"));
    }

    public PageResult<Task> listTasks(TaskQuery query) {
        TaskQuery effective = (query == null) ? TaskQuery.all() : query;
        return effective.apply(repository.findAll());
    }

    /** Replaces the editable fields. Keeps the id and parentId; keeps recurrence if none is sent. */
    public Task updateTask(int id, TaskRequest request) {
        Task existing = getTask(id);
        Task.Builder builder = validator.validate(request)
                .id(existing.getId())
                .parentId(existing.getParentId());
        if (request.getRecurrence() == null) {
            builder.recurrence(existing.getRecurrence());
        }
        Task saved = repository.save(builder.build());
        publish(TaskEventType.UPDATED, saved);
        return saved;
    }

    public Task completeTask(int id) {
        Task saved = repository.save(getTask(id).withCompleted(true));
        publish(TaskEventType.COMPLETED, saved);
        return saved;
    }

    /** Deletes the task and, if it is a parent, all its subtasks. Returns every deleted task. */
    public List<Task> deleteTask(int id) {
        Task task = getTask(id);
        List<Task> deleted = new ArrayList<>();
        for (Task subtask : findSubtasks(id)) {
            repository.delete(subtask.getId());
            deleted.add(subtask);
            publish(TaskEventType.DELETED, subtask);
        }
        repository.delete(id);
        deleted.add(task);
        publish(TaskEventType.DELETED, task);
        return deleted;
    }

    // -------------------------------------------------------------- subtasks

    public Task createSubtask(int parentId, TaskRequest request) {
        Task parent = getTask(parentId);
        if (parent.isSubtask()) {
            throw new ValidationException("parentId", "a subtask cannot have its own subtasks");
        }
        Task saved = repository.save(validator.validate(request).parentId(parentId).build());
        publish(TaskEventType.CREATED, saved);
        return saved;
    }

    public List<Task> listSubtasks(int parentId) {
        getTask(parentId); // 404 if the parent does not exist
        return findSubtasks(parentId);
    }

    private List<Task> findSubtasks(int parentId) {
        List<Task> result = new ArrayList<>();
        for (Task task : repository.findAll()) {
            if (task.getParentId() != null && task.getParentId() == parentId) {
                result.add(task);
            }
        }
        return result;
    }

    // ------------------------------------------------------------ AI features

    /**
     * Plain English -> task. The parser output is NEVER trusted: it goes through the
     * same validation as user input, and any problem becomes a 502 with nothing saved.
     */
    public Task createTaskFromText(String text) {
        if (text == null || text.isBlank()) {
            throw new ValidationException("text", "must not be empty");
        }

        ParsedTask parsed;
        try {
            parsed = parser.parse(text.trim(), LocalDate.now(clock).toString());
        } catch (ApiException e) {
            throw e;                                  // e.g. 503 when the API key is missing
        } catch (RuntimeException e) {
            throw new BadGatewayException("Task parser failed: " + e.getMessage());
        }
        if (parsed == null) {
            throw new BadGatewayException("Task parser returned no result");
        }

        TaskRequest request = new TaskRequest(parsed.getTitle(), parsed.getDescription(), "false",
                parsed.getDueDate(), null, parsed.getRecurrence());
        Task.Builder builder;
        try {
            builder = validator.validate(request);
        } catch (ValidationException e) {
            throw new BadGatewayException("The model returned an invalid task", e.getDetails());
        }

        Task saved = repository.save(builder.build());
        publish(TaskEventType.CREATED, saved);
        return saved;
    }

    /**
     * Splits a task into subtasks. Every item is validated FIRST; if any item is
     * invalid (or the model fails) nothing is saved: all or nothing.
     */
    public List<Task> breakDownTask(int id) {
        Task task = getTask(id);
        if (task.isSubtask()) {
            throw new ValidationException("id", "a subtask cannot be broken down");
        }

        List<TaskRequest> items;
        try {
            items = breakdownStrategy.breakDown(task);
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BadGatewayException("Breakdown failed: " + e.getMessage());
        }
        if (items == null || items.isEmpty()) {
            throw new BadGatewayException("Breakdown returned no subtasks");
        }

        // 1. validate everything
        List<Task.Builder> builders = new ArrayList<>();
        List<FieldIssue> issues = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            try {
                builders.add(validator.validate(items.get(i)).parentId(id));
            } catch (ValidationException e) {
                for (FieldIssue issue : e.getDetails()) {
                    issues.add(new FieldIssue("subtasks[" + i + "]." + issue.getField(), issue.getIssue()));
                }
            }
        }
        if (!issues.isEmpty()) {
            throw new BadGatewayException("The model returned invalid subtasks", issues);
        }

        // 2. only now save them all
        List<Task> saved = new ArrayList<>();
        for (Task.Builder builder : builders) {
            Task subtask = repository.save(builder.build());
            saved.add(subtask);
            publish(TaskEventType.CREATED, subtask);
        }
        return saved;
    }
}
