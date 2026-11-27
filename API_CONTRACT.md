# API Contract

This document describes every `TaskApi` operation, its inputs, its responses and the error format. If the service is later exposed over HTTP, this becomes the basis of the OpenAPI file; the HTTP route for each operation is listed.

Every operation returns an `ApiResponse` with:

- `status`: an HTTP-style status code
- `body`: a JSON object (shown below)

Operations never throw exceptions to the caller.

---

## Data types

### Task (response)

| Field | Type | Notes |
|---|---|---|
| `id` | integer | Assigned by the server, starting at 1 |
| `title` | string | Never empty |
| `description` | string | Never empty |
| `completed` | boolean | |
| `dueDate` | string or null | `YYYY-MM-DD` |
| `priority` | string | `LOW`, `MEDIUM` or `HIGH` (default `MEDIUM`) |
| `parentId` | integer or null | Set for subtasks |
| `recurrence` | string or null | `DAILY`, `WEEKLY`, `MONTHLY` or `YEARLY` |

### TaskRequest (input)

All values are strings, so the server decides what is valid.

| Field | Required | Rule |
|---|---|---|
| `title` | yes | Not empty or blank |
| `description` | yes | Not empty or blank |
| `completed` | yes | Exactly `"true"` or `"false"` (case-sensitive) |
| `dueDate` | no | A real calendar date in `YYYY-MM-DD` form; month and day are checked, including leap years (`2026-02-30` and `2025-02-29` are rejected) |
| `priority` | no | `LOW`, `MEDIUM` or `HIGH` (case-insensitive) |
| `recurrence` | no | `DAILY`, `WEEKLY`, `MONTHLY` or `YEARLY` (case-insensitive) |

Text values are trimmed before saving. All rule violations are reported together in one 400 response.

### Idempotency key

`createTask`, `createTaskFromText` and `breakDownTask` accept an optional `idempotencyKey` (the HTTP equivalent is an `Idempotency-Key` header).

| Situation | Result |
|---|---|
| Key is `null` | No idempotency; the operation runs every time |
| Key is blank | `400 VALIDATION_ERROR`, field `idempotencyKey` |
| New key | The operation runs; a **successful** response is stored under the key |
| Same key, same request | The stored response is returned; nothing is created and the LLM is not called |
| Same key, different request | `422 IDEMPOTENCY_CONFLICT` |
| Earlier call with this key failed | Failures are not stored, so the client can fix the input and retry with the same key |

The request fingerprint is the operation name plus every request field, so reusing a key for a different operation is also a 422.

---

## Error response

Every error, for every operation, has exactly this shape:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Validation failed",
    "details": [
      { "field": "title", "issue": "must not be empty" }
    ]
  }
}
```

- `code` and `message` are always strings.
- `details` is always an array: empty when there is nothing field-specific to report.

### Error codes

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Input breaks a rule; a subtask is given subtasks or broken down; invalid `page`/`size`; blank text or idempotency key |
| 404 | `NOT_FOUND` | No task has the given id (or parent id) |
| 422 | `IDEMPOTENCY_CONFLICT` | The idempotency key was already used with a different request |
| 500 | `INTERNAL_ERROR` | An unexpected bug; no internal details are exposed |
| 502 | `BAD_GATEWAY` | The LLM failed, timed out, returned unreadable output, or returned values that fail validation. `details` lists the invalid fields (for breakdowns, as `subtasks[i].field`). Nothing is saved. |
| 503 | `SERVICE_UNAVAILABLE` | An AI operation needs the LLM but `LLM_API_KEY` is not set |

---

## Operations

### createTask

`POST /tasks`

- **Input:** `TaskRequest`, optional `idempotencyKey`
- **201:** the created Task
- **Errors:** 400, 422

### getTask

`GET /tasks/{id}`

- **Input:** `id`
- **200:** the Task
- **Errors:** 404

### listTasks

`GET /tasks?completed=&priority=&search=&dueBefore=&dueAfter=&sort=&order=&page=&size=`

- **Input:** optional `TaskQuery` (all fields optional):

| Option | Meaning |
|---|---|
| `completed(boolean)` | Only completed / open tasks |
| `priority(Priority)` | Only this priority |
| `search(String)` | Case-insensitive match in title or description |
| `dueBefore(date)` / `dueAfter(date)` | Inclusive date range; tasks without a due date are excluded |
| `topLevelOnly()` | Exclude subtasks |
| `filter(TaskFilter)` | Any custom filter |
| `sortBy(...)` | `Sorts.ById` (default), `ByTitle`, `ByDueDate` (no date last), `ByPriority` |
| `descending()` | Reverse the sort order |
| `page(int)` | 1 or greater (default 1) |
| `size(int)` | 1 to 100 (default 10) |

All filters are combined with AND, then the result is sorted, then paginated.

- **200:**

```json
{ "data": [Task, ...], "page": 1, "size": 10, "totalItems": 2, "totalPages": 1 }
```

A page beyond the last page returns 200 with an empty `data` array.

- **Errors:** 400 (invalid `page` or `size`)

### updateTask

`PUT /tasks/{id}`

- **Input:** `id`, `TaskRequest`. Replaces title, description, completed, dueDate and priority. Keeps `id` and `parentId`, and keeps `recurrence` if none is sent.
- **200:** the updated Task
- **Errors:** 400, 404

### completeTask

`PATCH /tasks/{id}/complete`

- **Input:** `id`
- **200:** the Task with `completed: true`
- **Errors:** 404

### deleteTask

`DELETE /tasks/{id}`

- **Input:** `id`. Deleting a parent also deletes all its subtasks.
- **200:**

```json
{ "message": "Task 3 deleted", "deletedIds": [6, 7, 3] }
```

- **Errors:** 404

### createSubtask

`POST /tasks/{parentId}/subtasks`

- **Input:** `parentId`, `TaskRequest`
- **201:** the created Task with `parentId` set
- **Errors:** 400 (invalid input, or the parent is itself a subtask), 404 (unknown parent)

### listSubtasks

`GET /tasks/{parentId}/subtasks`

- **Input:** `parentId`
- **200:**

```json
{ "parentId": 3, "data": [Task, ...], "total": 1 }
```

- **Errors:** 404

### createTaskFromText

`POST /tasks/from-text`

- **Input:** `text` (plain English), optional `idempotencyKey`
- **Behaviour:** the text and today's date are sent to the configured `TaskParser` (LLM or rule-based). The result is validated with the same rules as `TaskRequest`, with `completed` set to `"false"`.
- **201:** the created Task
- **Errors:**
  - 400: blank text or blank key
  - 422: idempotency conflict
  - 502: model failure, timeout, unreadable or invalid output (nothing saved)
  - 503: `LLM_API_KEY` missing in LLM mode

### breakDownTask

`POST /tasks/{id}/breakdown`

- **Input:** `id`, optional `idempotencyKey`
- **Behaviour:** the configured `BreakdownStrategy` proposes subtasks. Every item is validated first; only if all are valid are they saved (all or nothing).
- **201:**

```json
{ "parentId": 3, "subtasks": [Task, ...] }
```

- **Errors:**
  - 400: the task is itself a subtask
  - 404: unknown id
  - 422: idempotency conflict
  - 502: model failure, empty result, or any invalid item (nothing saved)
  - 503: `LLM_API_KEY` missing in LLM mode
