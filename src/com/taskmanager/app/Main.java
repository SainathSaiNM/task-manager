package com.taskmanager.app;

import com.taskmanager.api.ApiResponse;
import com.taskmanager.api.IdempotencyStore;
import com.taskmanager.api.TaskApi;
import com.taskmanager.event.AuditTrailListener;
import com.taskmanager.event.ConsoleLogListener;
import com.taskmanager.model.Priority;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskRequest;
import com.taskmanager.parser.AnthropicLlmClient;
import com.taskmanager.parser.BreakdownStrategy;
import com.taskmanager.parser.LlmClient;
import com.taskmanager.parser.ParserFactory;
import com.taskmanager.parser.TaskParser;
import com.taskmanager.repository.InMemoryTaskRepository;
import com.taskmanager.service.TaskService;
import com.taskmanager.service.query.Sorts;
import com.taskmanager.service.query.TaskQuery;

import java.time.Duration;
import java.time.LocalDate;

/**
 * Walks through every feature and prints each ApiResponse.
 *
 * With LLM_API_KEY set, AI features use the real model. Without it, Main uses the
 * rule-based parser and breakdown, and shows the 503 a client gets from LLM mode.
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("Task Manager started");

        // ---------------- wiring (Spring would do this for us) ----------------
        InMemoryTaskRepository repository = InMemoryTaskRepository.getInstance();
        LlmClient llmClient = ParserFactory.defaultClient();
        TaskParser parser = ParserFactory.createParser(ParserFactory.Mode.AUTO, llmClient);
        BreakdownStrategy breakdown = ParserFactory.createBreakdownStrategy(ParserFactory.Mode.AUTO, llmClient);
        TaskService service = new TaskService(repository, parser, breakdown);
        TaskApi api = new TaskApi(service);

        System.out.println("AI mode: " + (ParserFactory.hasApiKey()
                ? "LLM (LLM_API_KEY found)"
                : "rule-based (LLM_API_KEY not set)"));

        // ---------------- Step 8: listeners ----------------
        ConsoleLogListener console = new ConsoleLogListener();
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(console);
        service.addListener(audit);

        // ---------------- Step 2: CRUD ----------------
        section("Step 2: CRUD");
        print("create", api.createTask(new TaskRequest(
                "Pay rent", "Transfer rent to landlord", "false", "2026-12-01", "HIGH")));
        print("create", api.createTask(new TaskRequest(
                "Buy groceries", "Milk, eggs and bread", "false", "2026-11-28", "MEDIUM")));
        print("create", api.createTask(new TaskRequest(
                "Plan trip", "Book flights, reserve hotel and pack bags", "false", null, "LOW")));
        print("get 1", api.getTask(1));
        print("update 2", api.updateTask(2, new TaskRequest(
                "Buy groceries", "Milk, eggs, bread and rice", "false", "2026-11-29", "low")));
        print("complete 1", api.completeTask(1));
        print("list", api.listTasks());

        // ---------------- Step 3: validation ----------------
        section("Step 3: Validation and error shape");
        print("empty title + bad completed", api.createTask(new TaskRequest(
                "  ", "desc", "yes", null, null)));
        print("impossible date 2026-02-30", api.createTask(new TaskRequest(
                "Test", "Bad date", "false", "2026-02-30", null)));
        print("non-leap 2025-02-29", api.createTask(new TaskRequest(
                "Test", "Bad date", "false", "2025-02-29", null)));
        print("bad priority", api.createTask(new TaskRequest(
                "Test", "Bad priority", "false", null, "URGENT")));
        print("unknown id 99", api.getTask(99));

        // ---------------- Step 4: AI task creation ----------------
        section("Step 4: Task from plain English");
        print("from text", api.createTaskFromText(
                "Remind me to pay electricity bill on the 5th of every month", null));
        print("from text", api.createTaskFromText("Call the dentist tomorrow", null));
        print("empty text", api.createTaskFromText("   ", null));

        if (!ParserFactory.hasApiKey()) {
            TaskService llmOnly = new TaskService(repository,
                    ParserFactory.createParser(ParserFactory.Mode.LLM, new AnthropicLlmClient(null, "none", Duration.ofSeconds(1))),
                    breakdown);
            print("LLM mode without key", new TaskApi(llmOnly).createTaskFromText("Pay rent tomorrow", null));
        }

        // ---------------- Step 5: subtasks ----------------
        section("Step 5: Subtasks and breakdown");
        print("subtask of 3", api.createSubtask(3, new TaskRequest(
                "Renew passport", "Check passport expiry date", "false", null, "HIGH")));
        print("subtasks of 3", api.listSubtasks(3));
        print("break down 3", api.breakDownTask(3, null));
        print("subtask of a subtask", api.createSubtask(6, new TaskRequest(
                "Nested", "Should fail", "false", null, null)));
        print("break down a subtask", api.breakDownTask(6, null));

        System.out.println("\nRepository BEFORE deleting task 3:");
        printRepository(repository);
        print("delete 3", api.deleteTask(3));
        System.out.println("Repository AFTER deleting task 3 (its subtasks are gone too):");
        printRepository(repository);

        // ---------------- Step 6: idempotency ----------------
        section("Step 6: Idempotent creation");
        TaskRequest gym = new TaskRequest("Gym", "Leg day", "false", null, null);
        int before = repository.findAll().size();
        print("first call  key=abc", api.createTask(gym, "abc"));
        print("retry       key=abc", api.createTask(gym, "abc"));
        print("other body  key=abc", api.createTask(new TaskRequest(
                "Swim", "Pool", "false", null, null), "abc"));
        System.out.println("Tasks before: " + before + ", after two identical calls: "
                + repository.findAll().size() + " (only one created)");

        // ---------------- Step 7: query ----------------
        section("Step 7: Filtering, search, sorting, pagination");
        api.createTask(new TaskRequest("Pay water bill", "Pay before due date", "false", "2026-12-10", "HIGH"));
        api.createTask(new TaskRequest("Pay internet bill", "Monthly broadband", "false", "2026-12-03", "HIGH"));
        print("open + HIGH + search 'pay', by dueDate, page 1 size 2", api.listTasks(TaskQuery.builder()
                .completed(false)
                .priority(Priority.HIGH)
                .search("pay")
                .sortBy(new Sorts.ByDueDate())
                .page(1).size(2)
                .build()));
        print("page beyond the last page", api.listTasks(TaskQuery.builder().page(50).size(10).build()));
        print("due before 2026-12-05, priority desc", api.listTasks(TaskQuery.builder()
                .dueBefore(LocalDate.of(2026, 12, 5))
                .sortBy(new Sorts.ByPriority()).descending()
                .build()));
        print("invalid page size", api.listTasks(TaskQuery.builder().size(0).build()));

        // ---------------- Step 8: observer ----------------
        section("Step 8: Events");
        System.out.println("Audit counts so far: " + audit.getCounts());
        service.removeListener(console);
        api.createTask(new TaskRequest("Silent task", "Console listener removed", "false", null, null));
        System.out.println("(no [event] line above: ConsoleLogListener was removed)");
        System.out.println("Audit counts now:    " + audit.getCounts());

        System.out.println("\nIdempotency keys stored: " + IdempotencyStore.getInstance().size());
        System.out.println("Done. Run com.taskmanager.app.TestRunner for the automated checks.");
    }

    private static void section(String name) {
        System.out.println();
        System.out.println("=== " + name + " ===");
    }

    private static void print(String label, ApiResponse response) {
        System.out.println(label + " -> " + response);
    }

    private static void printRepository(InMemoryTaskRepository repository) {
        for (Task task : repository.findAll()) {
            System.out.println("  #" + task.getId() + " " + task.getTitle()
                    + (task.isSubtask() ? " (subtask of " + task.getParentId() + ")" : ""));
        }
    }
}
