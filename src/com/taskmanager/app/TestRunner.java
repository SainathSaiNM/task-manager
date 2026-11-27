package com.taskmanager.app;

import com.taskmanager.api.ApiResponse;
import com.taskmanager.api.IdempotencyStore;
import com.taskmanager.api.TaskApi;
import com.taskmanager.event.AuditTrailListener;
import com.taskmanager.event.TaskEventType;
import com.taskmanager.model.Priority;
import com.taskmanager.model.TaskRequest;
import com.taskmanager.parser.FakeLlmClient;
import com.taskmanager.parser.FaultyLlmClient;
import com.taskmanager.parser.LlmClient;
import com.taskmanager.parser.ParserFactory;
import com.taskmanager.parser.RuleBasedBreakdownStrategy;
import com.taskmanager.parser.RuleBasedTaskParser;
import com.taskmanager.repository.InMemoryTaskRepository;
import com.taskmanager.service.DateValidator;
import com.taskmanager.service.TaskService;
import com.taskmanager.service.query.Sorts;
import com.taskmanager.service.query.TaskQuery;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * Plain-Java test runner (no test library). Prints PASS/FAIL per check and exits
 * with code 1 if anything failed. Needs no API key and no internet: every AI test
 * uses FakeLlmClient or FaultyLlmClient.
 *
 * "Today" is fixed to 2026-11-27 so relative dates are predictable.
 */
public class TestRunner {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-11-27T10:00:00Z"), ZoneOffset.UTC);

    private static final String GOOD_TASK_JSON =
            "{\"title\":\"Pay rent\",\"description\":\"Pay the monthly rent\",\"dueDate\":\"2026-12-01\",\"recurrence\":\"MONTHLY\"}";
    private static final String GOOD_BREAKDOWN =
            "Compare flights|Check prices on two airlines\nBook hotel|Reserve three nights near the centre\nPack bags|Pack clothes and documents";

    private static int passed = 0;
    private static int failed = 0;

    private static InMemoryTaskRepository repository;
    private static TaskService service;
    private static TaskApi api;

    public static void main(String[] args) {
        System.out.println("Running TestRunner (no API key or internet needed)\n");

        crudTests();
        validationTests();
        dateTests();
        aiCreationTests();
        faultyModelTests();
        subtaskTests();
        breakdownTests();
        idempotencyTests();
        queryTests();
        eventTests();

        System.out.println();
        System.out.println("Passed: " + passed + ", Failed: " + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ------------------------------------------------------------------ setup

    /** Fresh state for each group: the repository and idempotency store are Singletons. */
    private static void reset(LlmClient client, ParserFactory.Mode mode) {
        repository = InMemoryTaskRepository.getInstance();
        repository.clear();
        IdempotencyStore.getInstance().clear();
        service = new TaskService(repository,
                ParserFactory.createParser(mode, client),
                ParserFactory.createBreakdownStrategy(mode, client),
                FIXED_CLOCK);
        api = new TaskApi(service);
    }

    private static void resetWithFake(String reply) {
        reset(new FakeLlmClient(reply), ParserFactory.Mode.LLM);
    }

    private static void resetOffline() {
        repository = InMemoryTaskRepository.getInstance();
        repository.clear();
        IdempotencyStore.getInstance().clear();
        service = new TaskService(repository, new RuleBasedTaskParser(), new RuleBasedBreakdownStrategy(), FIXED_CLOCK);
        api = new TaskApi(service);
    }

    private static TaskRequest valid(String title) {
        return new TaskRequest(title, title + " description", "false", null, null);
    }

    // ------------------------------------------------------------------ tests

    private static void crudTests() {
        group("CRUD");
        resetOffline();
        ApiResponse created = api.createTask(new TaskRequest("Pay rent", "Transfer", "false", "2026-12-01", "HIGH"));
        check("create returns 201", created.getStatus() == 201);
        check("create assigns id 1", field(created, "id").equals(1));
        check("priority defaults to MEDIUM", field(api.createTask(valid("B")), "priority").equals("MEDIUM"));
        check("get existing returns 200", api.getTask(1).getStatus() == 200);
        check("get unknown returns 404", api.getTask(99).getStatus() == 404);
        check("404 uses NOT_FOUND code", errorCode(api.getTask(99)).equals("NOT_FOUND"));

        ApiResponse updated = api.updateTask(1, new TaskRequest("Pay rent", "Changed", "false", null, "LOW"));
        check("update returns 200", updated.getStatus() == 200);
        check("update keeps the id", field(updated, "id").equals(1));
        check("update changes fields", field(updated, "description").equals("Changed"));
        check("update unknown returns 404", api.updateTask(99, valid("X")).getStatus() == 404);

        check("complete sets completed=true", field(api.completeTask(1), "completed").equals(Boolean.TRUE));
        check("complete unknown returns 404", api.completeTask(99).getStatus() == 404);

        check("delete returns 200", api.deleteTask(2).getStatus() == 200);
        check("deleted task is gone", api.getTask(2).getStatus() == 404);
        check("delete unknown returns 404", api.deleteTask(2).getStatus() == 404);
    }

    private static void validationTests() {
        group("Validation and error shape");
        resetOffline();
        ApiResponse r = api.createTask(new TaskRequest("", "  ", "yes", "2026-13-01", "URGENT", "HOURLY"));
        check("invalid input returns 400", r.getStatus() == 400);
        check("code is VALIDATION_ERROR", errorCode(r).equals("VALIDATION_ERROR"));
        check("message is a string", error(r).get("message") instanceof String);
        check("all 6 problems reported at once", details(r).size() == 6);
        check("details have field and issue", details(r).get(0).containsKey("field") && details(r).get(0).containsKey("issue"));
        check("null request returns 400", api.createTask(null).getStatus() == 400);
        check("null title returns 400", api.createTask(new TaskRequest(null, "d", "false", null, null)).getStatus() == 400);
        check("completed 'TRUE' (wrong case) rejected", api.createTask(new TaskRequest("t", "d", "TRUE", null, null)).getStatus() == 400);
        check("completed missing rejected", api.createTask(new TaskRequest("t", "d", null, null, null)).getStatus() == 400);
        check("priority is case-insensitive", api.createTask(new TaskRequest("t", "d", "true", null, "high")).getStatus() == 201);
        check("invalid update returns 400", api.updateTask(1, new TaskRequest("", "d", "false", null, null)).getStatus() == 400);
        check("nothing saved on validation error", repository.findAll().size() == 1);
    }

    private static void dateTests() {
        group("Dates (leap years)");
        check("2026-02-30 rejected", DateValidator.parseStrict("2026-02-30") == null);
        check("2025-02-29 rejected (not a leap year)", DateValidator.parseStrict("2025-02-29") == null);
        check("2028-02-29 accepted (leap year)", DateValidator.parseStrict("2028-02-29") != null);
        check("1900-02-29 rejected (century)", DateValidator.parseStrict("1900-02-29") == null);
        check("2000-02-29 accepted (divisible by 400)", DateValidator.parseStrict("2000-02-29") != null);
        check("2026-04-31 rejected", DateValidator.parseStrict("2026-04-31") == null);
        check("2026-4-1 rejected (format)", DateValidator.parseStrict("2026-4-1") == null);
        check("27/11/2026 rejected (format)", DateValidator.parseStrict("27/11/2026") == null);
        resetOffline();
        check("API rejects 2026-02-30 with 400",
                api.createTask(new TaskRequest("t", "d", "false", "2026-02-30", null)).getStatus() == 400);
    }

    private static void aiCreationTests() {
        group("AI task creation (fake model)");
        resetWithFake(GOOD_TASK_JSON);
        ApiResponse r = api.createTaskFromText("Remind me to pay rent on the 1st of every month", null);
        check("from text returns 201", r.getStatus() == 201);
        check("title from model", field(r, "title").equals("Pay rent"));
        check("recurrence from model", field(r, "recurrence").equals("MONTHLY"));
        check("blank text returns 400", api.createTaskFromText("  ", null).getStatus() == 400);
        check("null text returns 400", api.createTaskFromText(null, null).getStatus() == 400);

        resetWithFake("```json\n" + GOOD_TASK_JSON + "\n```");
        check("JSON inside markdown fences still works",
                api.createTaskFromText("pay rent", null).getStatus() == 201);

        group("Rule-based parser (offline)");
        resetOffline();
        ApiResponse rule = api.createTaskFromText("Remind me to pay rent on the 1st of every month", null);
        check("rule-based returns 201", rule.getStatus() == 201);
        check("rule-based title is 'Pay rent'", field(rule, "title").equals("Pay rent"));
        check("rule-based dueDate is next 1st", field(rule, "dueDate").equals("2026-12-01"));
        check("rule-based recurrence MONTHLY", field(rule, "recurrence").equals("MONTHLY"));
        check("'tomorrow' resolves to 2026-11-28",
                field(api.createTaskFromText("Call mom tomorrow", null), "dueDate").equals("2026-11-28"));
        check("'31st' skips short months correctly",
                field(api.createTaskFromText("Pay bill on the 31st", null), "dueDate").equals("2026-12-31"));

        group("Missing API key");
        reset(new com.taskmanager.parser.AnthropicLlmClient(null, "none", java.time.Duration.ofSeconds(1)),
                ParserFactory.Mode.LLM);
        ApiResponse noKey = api.createTaskFromText("pay rent tomorrow", null);
        check("missing key returns 503", noKey.getStatus() == 503);
        check("503 uses SERVICE_UNAVAILABLE", errorCode(noKey).equals("SERVICE_UNAVAILABLE"));
        check("nothing saved without key", repository.findAll().isEmpty());
    }

    private static void faultyModelTests() {
        group("Never trust the model (faulty fake)");
        for (FaultyLlmClient.Fault fault : FaultyLlmClient.Fault.values()) {
            reset(new FaultyLlmClient(fault), ParserFactory.Mode.LLM);
            ApiResponse r = api.createTaskFromText("pay rent", null);
            check(fault + " -> 502", r.getStatus() == 502);
            check(fault + " -> nothing saved", repository.findAll().isEmpty());
        }
        reset(new FaultyLlmClient(FaultyLlmClient.Fault.IMPOSSIBLE_DATE), ParserFactory.Mode.LLM);
        ApiResponse r = api.createTaskFromText("pay rent", null);
        check("502 details name the bad field", details(r).size() == 1 && details(r).get(0).get("field").equals("dueDate"));
    }

    private static void subtaskTests() {
        group("Subtasks");
        resetOffline();
        api.createTask(valid("Parent"));
        ApiResponse sub = api.createSubtask(1, valid("Child"));
        check("create subtask returns 201", sub.getStatus() == 201);
        check("subtask has parentId", field(sub, "parentId").equals(1));
        check("subtask of unknown parent returns 404", api.createSubtask(99, valid("X")).getStatus() == 404);
        check("subtask of a subtask returns 400", api.createSubtask(2, valid("Grandchild")).getStatus() == 400);
        check("invalid subtask returns 400", api.createSubtask(1, new TaskRequest("", "d", "false", null, null)).getStatus() == 400);
        ApiResponse list = api.listSubtasks(1);
        check("list subtasks returns 1 item", list.getStatus() == 200 && ((List<?>) body(list).get("data")).size() == 1);
        check("list subtasks of unknown returns 404", api.listSubtasks(99).getStatus() == 404);
        api.deleteTask(1);
        check("deleting parent deletes subtasks", repository.findAll().isEmpty());
    }

    private static void breakdownTests() {
        group("Breakdown");
        resetWithFake(GOOD_BREAKDOWN);
        api.createTask(valid("Plan trip"));
        ApiResponse r = api.breakDownTask(1, null);
        check("breakdown returns 201", r.getStatus() == 201);
        check("breakdown creates 3 subtasks", ((List<?>) body(r).get("subtasks")).size() == 3);
        check("breakdown unknown id returns 404", api.breakDownTask(99, null).getStatus() == 404);
        check("breaking down a subtask returns 400", api.breakDownTask(2, null).getStatus() == 400);

        resetWithFake("1. Compare flights|Check prices\n- Book hotel|Reserve a room");
        api.createTask(valid("Plan trip"));
        check("numbering and bullets are tolerated", api.breakDownTask(1, null).getStatus() == 201);

        resetWithFake("Compare flights|Check prices\nBook hotel without separator");
        api.createTask(valid("Plan trip"));
        ApiResponse bad = api.breakDownTask(1, null);
        check("one invalid line -> 502", bad.getStatus() == 502);
        check("one invalid line -> NO subtasks saved", repository.findAll().size() == 1);

        resetWithFake("\n\n");
        api.createTask(valid("Plan trip"));
        check("empty reply -> 502", api.breakDownTask(1, null).getStatus() == 502);

        reset(new FaultyLlmClient(FaultyLlmClient.Fault.THROWS), ParserFactory.Mode.LLM);
        api.createTask(valid("Plan trip"));
        check("model failure -> 502", api.breakDownTask(1, null).getStatus() == 502);
        check("model failure -> nothing saved", repository.findAll().size() == 1);

        resetOffline();
        api.createTask(new TaskRequest("Groceries", "Buy milk, eggs and bread", "false", null, null));
        check("rule-based breakdown splits into 3",
                ((List<?>) body(api.breakDownTask(1, null)).get("subtasks")).size() == 3);
    }

    private static void idempotencyTests() {
        group("Idempotency");
        resetOffline();
        TaskRequest req = valid("Gym");
        ApiResponse first = api.createTask(req, "key-1");
        ApiResponse second = api.createTask(req, "key-1");
        check("same key + same request returns same response", first.toJson().equals(second.toJson()));
        check("only one task created", repository.findAll().size() == 1);
        ApiResponse conflict = api.createTask(valid("Swim"), "key-1");
        check("same key + different request returns 422", conflict.getStatus() == 422);
        check("422 uses IDEMPOTENCY_CONFLICT", errorCode(conflict).equals("IDEMPOTENCY_CONFLICT"));
        check("blank key returns 400", api.createTask(req, " ").getStatus() == 400);
        check("no key creates every time", api.createTask(req).getStatus() == 201
                && api.createTask(req).getStatus() == 201 && repository.findAll().size() == 3);

        resetOffline();
        api.createTask(new TaskRequest("", "d", "false", null, null), "key-2");
        check("failed request is not stored, retry after fix works",
                api.createTask(valid("Fixed"), "key-2").getStatus() == 201);

        FakeLlmClient fake = new FakeLlmClient(GOOD_TASK_JSON);
        reset(fake, ParserFactory.Mode.LLM);
        api.createTaskFromText("pay rent", "key-3");
        api.createTaskFromText("pay rent", "key-3");
        check("repeated key never calls the model twice", fake.getCallCount() == 1);
        check("repeated text key creates one task", repository.findAll().size() == 1);

        FakeLlmClient breakdownFake = new FakeLlmClient(GOOD_BREAKDOWN);
        reset(breakdownFake, ParserFactory.Mode.LLM);
        api.createTask(valid("Plan trip"));
        api.breakDownTask(1, "key-4");
        api.breakDownTask(1, "key-4");
        check("repeated breakdown key creates subtasks once", repository.findAll().size() == 4);
        check("repeated breakdown key calls model once", breakdownFake.getCallCount() == 1);
    }

    private static void queryTests() {
        group("Filtering, search, sorting, pagination");
        resetOffline();
        api.createTask(new TaskRequest("Pay rent", "Monthly rent", "false", "2026-12-01", "HIGH"));
        api.createTask(new TaskRequest("Pay water bill", "Utilities", "false", "2026-12-10", "HIGH"));
        api.createTask(new TaskRequest("Pay internet", "Broadband", "true", "2026-12-03", "HIGH"));
        api.createTask(new TaskRequest("Read book", "Chapter 3", "false", null, "LOW"));
        api.createTask(new TaskRequest("Walk dog", "Evening walk", "false", "2026-11-30", "MEDIUM"));

        ApiResponse combined = api.listTasks(TaskQuery.builder()
                .completed(false).priority(Priority.HIGH).search("PAY")
                .sortBy(new Sorts.ByDueDate()).page(1).size(1).build());
        check("filters + search + sort + page together", ids(combined).equals(List.of(1)));
        check("totalItems counts all matches", body(combined).get("totalItems").equals(2));
        check("totalPages is 2", body(combined).get("totalPages").equals(2));

        check("page 2 returns the next item", ids(api.listTasks(TaskQuery.builder()
                .completed(false).priority(Priority.HIGH).search("pay")
                .sortBy(new Sorts.ByDueDate()).page(2).size(1).build())).equals(List.of(2)));
        check("page beyond last returns empty list with 200",
                ids(api.listTasks(TaskQuery.builder().page(9).size(10).build())).isEmpty());
        check("page 0 returns 400", api.listTasks(TaskQuery.builder().page(0).build()).getStatus() == 400);
        check("size 101 returns 400", api.listTasks(TaskQuery.builder().size(101).build()).getStatus() == 400);
        check("sort by title", ids(api.listTasks(TaskQuery.builder()
                .sortBy(new Sorts.ByTitle()).build())).equals(List.of(3, 1, 2, 4, 5)));
        check("dueDate sort puts no-date tasks last", ids(api.listTasks(TaskQuery.builder()
                .sortBy(new Sorts.ByDueDate()).build())).equals(List.of(5, 1, 3, 2, 4)));
        check("priority descending puts HIGH first", ids(api.listTasks(TaskQuery.builder()
                .sortBy(new Sorts.ByPriority()).descending().size(3).build())).equals(List.of(3, 2, 1)));
        check("custom filter without editing TaskQuery (Open/Closed)", ids(api.listTasks(TaskQuery.builder()
                .filter(task -> task.getTitle().startsWith("W")).build())).equals(List.of(5)));
        check("dueBefore filter", ids(api.listTasks(TaskQuery.builder()
                .dueBefore(java.time.LocalDate.of(2026, 12, 1)).build())).equals(List.of(1, 5)));
    }

    private static void eventTests() {
        group("Events (Observer)");
        resetOffline();
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(audit);
        api.createTask(valid("A"));
        api.updateTask(1, valid("A2"));
        api.completeTask(1);
        api.createSubtask(1, valid("Child"));
        api.deleteTask(1);
        check("CREATED counted twice", audit.getCount(TaskEventType.CREATED) == 2);
        check("UPDATED counted once", audit.getCount(TaskEventType.UPDATED) == 1);
        check("COMPLETED counted once", audit.getCount(TaskEventType.COMPLETED) == 1);
        check("DELETED counted for parent and subtask", audit.getCount(TaskEventType.DELETED) == 2);
        api.createTask(new TaskRequest("", "d", "false", null, null));
        check("failed operation publishes nothing", audit.getCount(TaskEventType.CREATED) == 2);
        service.removeListener(audit);
        api.createTask(valid("B"));
        check("removed listener gets no more events", audit.getCount(TaskEventType.CREATED) == 2);
        service.addListener((type, task) -> { throw new RuntimeException("broken listener"); });
        check("a broken listener does not break the operation", api.createTask(valid("C")).getStatus() == 201);
    }

    // ---------------------------------------------------------------- helpers

    private static void group(String name) {
        System.out.println("-- " + name);
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("PASS  " + name);
        } else {
            failed++;
            System.out.println("FAIL  " + name);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(ApiResponse response) {
        return (Map<String, Object>) response.getBody();
    }

    private static Object field(ApiResponse response, String name) {
        Object value = body(response).get(name);
        return value == null ? "null" : value;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> error(ApiResponse response) {
        return (Map<String, Object>) body(response).get("error");
    }

    private static String errorCode(ApiResponse response) {
        return String.valueOf(error(response).get("code"));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> details(ApiResponse response) {
        return (List<Map<String, Object>>) error(response).get("details");
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> ids(ApiResponse response) {
        List<Map<String, Object>> data = (List<Map<String, Object>>) body(response).get("data");
        List<Integer> result = new java.util.ArrayList<>();
        for (Map<String, Object> task : data) {
            result.add((Integer) task.get("id"));
        }
        return result;
    }
}
