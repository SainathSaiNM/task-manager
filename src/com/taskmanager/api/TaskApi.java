package com.taskmanager.api;

import com.taskmanager.exception.ApiException;
import com.taskmanager.exception.ValidationException;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskRequest;
import com.taskmanager.service.TaskService;
import com.taskmanager.service.query.PageResult;
import com.taskmanager.service.query.TaskQuery;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The public operations ("endpoints"). Plays the role of a Spring @RestController:
 * it calls TaskService and turns the result, or the exception, into an ApiResponse.
 *
 * Every method ALWAYS returns an ApiResponse and never throws.
 * The comment above each method shows the HTTP route it would map to.
 */
public class TaskApi {

    private final TaskService service;
    private final IdempotencyStore idempotencyStore;

    public TaskApi(TaskService service) {
        this(service, IdempotencyStore.getInstance());
    }

    public TaskApi(TaskService service, IdempotencyStore idempotencyStore) {
        this.service = service;
        this.idempotencyStore = idempotencyStore;
    }

    // ---------------------------------------------------------------- CRUD

    /** POST /tasks */
    public ApiResponse createTask(TaskRequest request) {
        return createTask(request, null);
    }

    /** POST /tasks with an Idempotency-Key header */
    public ApiResponse createTask(TaskRequest request, String idempotencyKey) {
        String fingerprint = "createTask|" + (request == null ? "null" : request.fingerprint());
        return idempotent(idempotencyKey, fingerprint,
                () -> handle(201, () -> service.createTask(request).toMap()));
    }

    /** GET /tasks/{id} */
    public ApiResponse getTask(int id) {
        return handle(200, () -> service.getTask(id).toMap());
    }

    /** GET /tasks (first page, sorted by id) */
    public ApiResponse listTasks() {
        return listTasks(TaskQuery.all());
    }

    /** GET /tasks?completed=..&priority=..&search=..&sort=..&page=..&size=.. */
    public ApiResponse listTasks(TaskQuery query) {
        return handle(200, () -> {
            PageResult<Task> result = service.listTasks(query);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("data", toMaps(result.getItems()));
            body.put("page", result.getPage());
            body.put("size", result.getSize());
            body.put("totalItems", result.getTotalItems());
            body.put("totalPages", result.getTotalPages());
            return body;
        });
    }

    /** PUT /tasks/{id} */
    public ApiResponse updateTask(int id, TaskRequest request) {
        return handle(200, () -> service.updateTask(id, request).toMap());
    }

    /** PATCH /tasks/{id}/complete */
    public ApiResponse completeTask(int id) {
        return handle(200, () -> service.completeTask(id).toMap());
    }

    /** DELETE /tasks/{id} (also deletes its subtasks) */
    public ApiResponse deleteTask(int id) {
        return handle(200, () -> {
            List<Task> deleted = service.deleteTask(id);
            List<Integer> ids = new ArrayList<>();
            for (Task task : deleted) {
                ids.add(task.getId());
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("message", "Task " + id + " deleted");
            body.put("deletedIds", ids);
            return body;
        });
    }

    // ------------------------------------------------------------ subtasks

    /** POST /tasks/{parentId}/subtasks */
    public ApiResponse createSubtask(int parentId, TaskRequest request) {
        return handle(201, () -> service.createSubtask(parentId, request).toMap());
    }

    /** GET /tasks/{parentId}/subtasks */
    public ApiResponse listSubtasks(int parentId) {
        return handle(200, () -> {
            List<Task> subtasks = service.listSubtasks(parentId);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("parentId", parentId);
            body.put("data", toMaps(subtasks));
            body.put("total", subtasks.size());
            return body;
        });
    }

    // ---------------------------------------------------------- AI features

    /** POST /tasks/from-text with an optional Idempotency-Key header */
    public ApiResponse createTaskFromText(String text, String idempotencyKey) {
        String fingerprint = "createTaskFromText|" + text;
        return idempotent(idempotencyKey, fingerprint,
                () -> handle(201, () -> service.createTaskFromText(text).toMap()));
    }

    /** POST /tasks/{id}/breakdown with an optional Idempotency-Key header */
    public ApiResponse breakDownTask(int id, String idempotencyKey) {
        String fingerprint = "breakDownTask|" + id;
        return idempotent(idempotencyKey, fingerprint, () -> handle(201, () -> {
            List<Task> subtasks = service.breakDownTask(id);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("parentId", id);
            body.put("subtasks", toMaps(subtasks));
            return body;
        }));
    }

    // ------------------------------------------------------------- helpers

    /**
     * The single try/catch for every operation. ApiException -> its own status and
     * the standard error shape; anything unexpected -> 500 in the same shape.
     */
    private ApiResponse handle(int successStatus, Supplier<Object> action) {
        try {
            return new ApiResponse(successStatus, action.get());
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return ErrorResponseFactory.internalError();
        }
    }

    /** A null key means "no idempotency"; a blank key is a client mistake (400). */
    private ApiResponse idempotent(String key, String fingerprint, Supplier<ApiResponse> action) {
        if (key != null && key.isBlank()) {
            return ErrorResponseFactory.from(new ValidationException("idempotencyKey", "must not be blank"));
        }
        return idempotencyStore.execute(key, fingerprint, action);
    }

    private static List<Map<String, Object>> toMaps(List<Task> tasks) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Task task : tasks) {
            list.add(task.toMap());
        }
        return list;
    }
}
