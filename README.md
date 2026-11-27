# Task Manager (plain Java + LLM)

A task manager written in plain Java 17 with **no framework and no external libraries**. It can use an LLM to turn plain English such as *"Remind me to pay rent on the 1st of every month"* into a structured task, and to break big tasks into subtasks.

The service is built like a REST API without a web framework. Every operation is a Java method on `TaskApi` that returns an `ApiResponse` holding a status code (200, 201, 400, 404, 422, 500, 502, 503) and a JSON-style body. Because the layers are separated, the same service classes could later sit behind Spring Boot controllers without changes.

**Features:** CRUD, validation with one consistent error shape, AI task creation, subtasks and AI breakdown, safe retries (idempotency keys), filtering, search, sorting and pagination, and events (Observer).

---

## Package structure

```
src/com/taskmanager/
├── app/          Main (demo of every feature), TestRunner (113 automated checks)
├── api/          TaskApi (public operations), ApiResponse, ErrorResponseFactory, IdempotencyStore
├── service/      TaskService (business logic), TaskValidator, DateValidator
│   └── query/    TaskQuery (Builder), TaskFilter + Filters, SortStrategy + Sorts, PageResult
├── repository/   TaskRepository (interface), InMemoryTaskRepository (Singleton)
├── model/        Task (immutable, Builder), TaskRequest, Priority
├── parser/       TaskParser, BreakdownStrategy, LLM + rule-based implementations,
│                 LlmClient, AnthropicLlmClient, SimpleJson, ParserFactory,
│                 FakeLlmClient, FaultyLlmClient (test doubles)
├── event/        TaskEventListener, TaskEventType, ConsoleLogListener, AuditTrailListener
└── exception/    ApiException and subclasses, FieldIssue
```

Request flow:

```
Main / TestRunner ──> TaskApi ──> TaskService ──> TaskRepository (interface)
                      status +     rules,           └─ InMemoryTaskRepository (Singleton)
                      error shape  validation   ──> TaskParser / BreakdownStrategy (interfaces)
                                                     └─ LLM or rule-based (chosen by ParserFactory)
```

---

## Setup

**Requirements:** JDK 17 or newer. No libraries are needed.

### Compile and run from the command line

Windows (cmd), from the project folder:

```cmd
dir /s /b src\*.java > sources.txt
javac -d out @sources.txt
java -cp out com.taskmanager.app.Main
java -cp out com.taskmanager.app.TestRunner
```

macOS / Linux:

```bash
javac -d out $(find src -name "*.java")
java -cp out com.taskmanager.app.Main
java -cp out com.taskmanager.app.TestRunner
```

### Run from an IDE (STS / Eclipse / IntelliJ)

Import the folder as a Java project with `src` as the source folder, then run `com.taskmanager.app.Main` or `com.taskmanager.app.TestRunner`.

### Setting the LLM API key

AI features call the Anthropic Messages API. The key is read with `System.getenv("LLM_API_KEY")` and is **never** stored in the code or committed.

```cmd
:: Windows (cmd), current window only
set LLM_API_KEY=your-key-here
:: optional, defaults to claude-haiku-4-5
set LLM_MODEL=claude-haiku-4-5
```

```bash
# macOS / Linux
export LLM_API_KEY=your-key-here
```

In STS: **Run → Run Configurations → Main → Environment → Add** `LLM_API_KEY`.

**Behaviour without a key:**

- `Main` uses `ParserFactory.Mode.AUTO`, so it falls back to the rule-based parser and breakdown, and also shows the **503** that a client receives in LLM mode without a key.
- `TestRunner` needs no key and no internet at all: every AI test uses `FakeLlmClient` or `FaultyLlmClient`.

---

## API operations

All operations are methods on `TaskApi`. Every method returns an `ApiResponse` and never throws. The "HTTP equivalent" column shows the route each method would map to if exposed over HTTP.

| Operation | HTTP equivalent | Parameters | Success | Errors |
|---|---|---|---|---|
| `createTask` | `POST /tasks` | `TaskRequest`, optional `idempotencyKey` | 201 | 400, 422 |
| `getTask` | `GET /tasks/{id}` | `int id` | 200 | 404 |
| `listTasks` | `GET /tasks?...` | optional `TaskQuery` | 200 | 400 |
| `updateTask` | `PUT /tasks/{id}` | `int id`, `TaskRequest` | 200 | 400, 404 |
| `completeTask` | `PATCH /tasks/{id}/complete` | `int id` | 200 | 404 |
| `deleteTask` | `DELETE /tasks/{id}` | `int id` (also deletes subtasks) | 200 | 404 |
| `createSubtask` | `POST /tasks/{id}/subtasks` | `int parentId`, `TaskRequest` | 201 | 400, 404 |
| `listSubtasks` | `GET /tasks/{id}/subtasks` | `int parentId` | 200 | 404 |
| `createTaskFromText` | `POST /tasks/from-text` | `String text`, optional `idempotencyKey` | 201 | 400, 422, 502, 503 |
| `breakDownTask` | `POST /tasks/{id}/breakdown` | `int id`, optional `idempotencyKey` | 201 | 400, 404, 422, 502, 503 |

Any unexpected bug returns **500** in the same error shape. The full contract is in [API_CONTRACT.md](API_CONTRACT.md).

### Example calls and printed responses

**Create**

```java
api.createTask(new TaskRequest("Pay rent", "Transfer rent to landlord", "false", "2026-12-01", "HIGH"));
```
```json
HTTP 201 {"id":1,"title":"Pay rent","description":"Transfer rent to landlord","completed":false,"dueDate":"2026-12-01","priority":"HIGH","parentId":null,"recurrence":null}
```

**Get**

```java
api.getTask(1);
```
```json
HTTP 200 {"id":1,"title":"Pay rent","description":"Transfer rent to landlord","completed":false,"dueDate":"2026-12-01","priority":"HIGH","parentId":null,"recurrence":null}
```

**Update**

```java
api.updateTask(2, new TaskRequest("Buy groceries", "Milk, eggs, bread and rice", "false", "2026-11-29", "low"));
```
```json
HTTP 200 {"id":2,"title":"Buy groceries","description":"Milk, eggs, bread and rice","completed":false,"dueDate":"2026-11-29","priority":"LOW","parentId":null,"recurrence":null}
```

**Complete**

```java
api.completeTask(1);
```
```json
HTTP 200 {"id":1,"title":"Pay rent", ... ,"completed":true, ...}
```

**List with filters, search, sorting and pagination**

```java
api.listTasks(TaskQuery.builder()
        .completed(false)
        .priority(Priority.HIGH)
        .search("pay")
        .sortBy(new Sorts.ByDueDate())
        .page(1).size(2)
        .build());
```
```json
HTTP 200 {"data":[{"id":12,"title":"Pay internet bill",...,"dueDate":"2026-12-03",...},{"id":11,"title":"Pay water bill",...,"dueDate":"2026-12-10",...}],"page":1,"size":2,"totalItems":2,"totalPages":1}
```

A page past the end returns `200` with an empty `data` list:

```json
HTTP 200 {"data":[],"page":50,"size":10,"totalItems":7,"totalPages":1}
```

**Delete (cascades to subtasks)**

```java
api.deleteTask(3);
```
```json
HTTP 200 {"message":"Task 3 deleted","deletedIds":[6,7,8,9,3]}
```

**Create subtask / list subtasks**

```java
api.createSubtask(3, new TaskRequest("Renew passport", "Check passport expiry date", "false", null, "HIGH"));
api.listSubtasks(3);
```
```json
HTTP 201 {"id":6,"title":"Renew passport","description":"Check passport expiry date","completed":false,"dueDate":null,"priority":"HIGH","parentId":3,"recurrence":null}
HTTP 200 {"parentId":3,"data":[{"id":6,"title":"Renew passport",...}],"total":1}
```

**AI task creation**

```java
api.createTaskFromText("Remind me to pay electricity bill on the 5th of every month", "key-123");
```
```json
HTTP 201 {"id":4,"title":"Pay electricity bill","description":"Remind me to pay electricity bill on the 5th of every month","completed":false,"dueDate":"2026-12-05","priority":"MEDIUM","parentId":null,"recurrence":"MONTHLY"}
```

**AI breakdown**

```java
api.breakDownTask(3, "key-456");
```
```json
HTTP 201 {"parentId":3,"subtasks":[{"id":7,"title":"Book flights",...,"parentId":3},{"id":8,"title":"Reserve hotel",...},{"id":9,"title":"Pack bags",...}]}
```

**Validation error (several problems reported at once)**

```java
api.createTask(new TaskRequest("  ", "desc", "yes", null, null));
```
```json
HTTP 400 {"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"title","issue":"must not be empty"},{"field":"completed","issue":"must be \"true\" or \"false\""}]}}
```

**Other errors**

```json
HTTP 404 {"error":{"code":"NOT_FOUND","message":"Task 99 not found","details":[]}}
HTTP 422 {"error":{"code":"IDEMPOTENCY_CONFLICT","message":"Idempotency key 'abc' was already used with a different request","details":[]}}
HTTP 400 {"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"parentId","issue":"a subtask cannot have its own subtasks"}]}}
HTTP 502 {"error":{"code":"BAD_GATEWAY","message":"The model returned an invalid task","details":[{"field":"dueDate","issue":"must be a real date in YYYY-MM-DD format"}]}}
HTTP 503 {"error":{"code":"SERVICE_UNAVAILABLE","message":"LLM_API_KEY is not set, so AI features are unavailable","details":[]}}
```

---

## Design patterns and principles

| Pattern | Where | Why |
|---|---|---|
| **Builder** | `Task.Builder`, `TaskQuery.Builder` | `Task` has 3 required and 5 optional fields; every field of `TaskQuery` is optional. Builders keep calls readable and objects immutable. |
| **Singleton** | `InMemoryTaskRepository`, `IdempotencyStore` | One shared store for the whole program. Eager initialisation is thread-safe; methods are `synchronized`. |
| **Factory** | `ErrorResponseFactory`, `ParserFactory` | The error shape is built in one place; the choice of LLM vs rule-based strategy is made in one place. |
| **Strategy** | `TaskParser`, `BreakdownStrategy`, `TaskFilter`, `SortStrategy` | The service works with any implementation; new parsers, filters and sorts plug in without editing existing classes. |
| **Observer** | `TaskEventListener`, `TaskService.addListener/removeListener` | Logging and auditing react to changes without the service knowing about them. |

**SOLID highlights**

- **Single Responsibility:** `TaskApi` maps results to responses, `TaskService` holds the rules, `TaskValidator` validates, and the repository stores.
- **Open/Closed:** add a filter by writing a class that implements `TaskFilter` and passing it to `TaskQuery.Builder.filter(...)`. `TestRunner` proves it with a lambda filter.
- **Dependency Inversion:** `TaskService` receives `TaskRepository`, `TaskParser` and `BreakdownStrategy` interfaces through its constructor.

---

## Plugging in another parser

`TaskParser` is the extension point for AI task creation:

```java
public interface TaskParser {
    ParsedTask parse(String text, String today);   // today = "YYYY-MM-DD"
}
```

To add one (for example a parser for another provider, or a smarter offline parser):

1. Write a class that implements `TaskParser` and returns a `ParsedTask` (title, description, dueDate, recurrence as Strings).
2. Throw any `RuntimeException` on failure; the service turns it into a 502.
3. Pass it to the `TaskService` constructor, or add a case to `ParserFactory`.

You don't need to validate inside the parser: `TaskService` validates every `ParsedTask` with the same rules as user input. To support another LLM provider, implement `LlmClient` (`String complete(String prompt)`) instead and reuse `LlmTaskParser` and `LlmBreakdownStrategy`.

---

## Prompts

### Task creation (`LlmTaskParser.buildPrompt`)

```
You convert a task written in plain English into JSON.
Today's date is 2026-11-27 (Friday).

Reply with ONLY a JSON object, with no markdown and no explanation, using exactly these fields:
{"title": string, "description": string, "dueDate": string or null, "recurrence": string or null}

Rules:
- title: a short imperative summary of at most 8 words, for example "Pay rent".
- description: one sentence with the details; if there are none, repeat the request.
- dueDate: the next date the task is due, as YYYY-MM-DD, worked out from today's date. Use null if no date is mentioned.
- recurrence: one of "DAILY", "WEEKLY", "MONTHLY", "YEARLY", or null if it does not repeat.
- Do not invent details that are not in the request.

Request: """Remind me to pay rent on the 1st of every month"""
```

**Why it is written this way:**

- **Today's date and weekday** are included, because the model cannot know them and needs them to resolve "tomorrow" or "next Friday".
- **"ONLY a JSON object"** plus the exact field list makes the reply machine-readable. `SimpleJson.extractObject` still tolerates markdown fences in case the model adds them.
- **Fixed formats and allowed values** (`YYYY-MM-DD`, the four recurrence values) match what `TaskValidator` accepts, so a well-behaved model passes validation.
- **"Do not invent details"** reduces hallucinated dates and descriptions.
- **Triple quotes around the request** separate the user's text from the instructions.
- The output is still never trusted: it goes through `TaskValidator`, and anything invalid becomes a 502 with nothing saved.

### Breakdown (`LlmBreakdownStrategy.buildPrompt`)

```
Break the following task into 2 to 6 concrete, actionable subtasks.
Task title: Plan trip
Task description: Book flights, reserve hotel and pack bags

Reply with ONLY the subtasks, one per line, in exactly this format:
title|description

Rules:
- No numbering, bullets, headings, blank lines or any other text.
- The title is at most 8 words; the description is one sentence.
- Do not use the | character anywhere except as the separator.
```

**Why it is written this way:**

- **A line format instead of JSON** is easy to parse with `split` and `indexOf`, as the brief asks.
- **"2 to 6"** keeps the list useful and bounded.
- **Forbidding `|` elsewhere** keeps the separator unambiguous.
- The parser still strips `1.` and `-` because models often add them anyway. A line without `|` is kept so that validation reports it, and then **no** subtasks are saved (all or nothing).

---

## Testing: what the AI-generated tests missed

`TestRunner` was generated with an AI assistant and then reviewed against the brief. A first-pass AI test list tends to cover the happy paths (create, get, list, one validation error, one successful text-to-task call). The review looked for the cases the brief calls out, and these were added or made explicit (`TestRunner` now has **113 checks**):

- **Several validation errors at once:** six bad fields in one request must give six `details` entries, and `code` and `message` must be strings.
- **Impossible and leap-year dates:** `2026-02-30`, `2025-02-29`, `1900-02-29` (century), `2000-02-29` (divisible by 400) and wrong formats.
- **Bad model output:** `FaultyLlmClient` returns an empty title, an impossible date, a wrong type, malformed text, an exception and a timeout. Each must return 502 **and save nothing**.
- **Partial breakdowns:** one invalid line among valid ones must save **no** subtasks.
- **Idempotency edge cases:** same key with a different request (422), failed requests not being stored so a fixed retry works, a blank key, and proof that a repeated key **never calls the fake model twice**.
- **Subtask rules:** a subtask of a subtask, breaking down a subtask, and cascade delete.
- **Pagination edges:** a page beyond the last page, page 0, size 0 and size 101.
- **Missing API key** returning 503.
- **Listener robustness:** a listener that throws must not break the operation, and a removed listener must get no more events.
- **Deterministic dates:** tests use a fixed `Clock`, so "tomorrow" checks do not depend on the day they run.

> Author's note: replace or extend this section with what you saw when you ran and critiqued the tests yourself (for example, a case that failed at first and what you changed).
