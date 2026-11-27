package com.taskmanager.parser;

/** Test double that misbehaves in a chosen way, to prove the service never trusts the model. */
public class FaultyLlmClient implements LlmClient {

    public enum Fault {
        EMPTY_TITLE,      // valid JSON, but title is ""
        IMPOSSIBLE_DATE,  // valid JSON, but dueDate is 2026-02-30
        WRONG_TYPE,       // title is a number instead of a string
        MALFORMED,        // not JSON at all
        THROWS,           // the call itself fails
        TIMEOUT           // the call times out
    }

    private final Fault fault;
    private int callCount = 0;

    public FaultyLlmClient(Fault fault) {
        this.fault = fault;
    }

    @Override
    public synchronized String complete(String prompt) {
        callCount++;
        switch (fault) {
            case EMPTY_TITLE:
                return "{\"title\":\"\",\"description\":\"Something\",\"dueDate\":null,\"recurrence\":null}";
            case IMPOSSIBLE_DATE:
                return "{\"title\":\"Pay rent\",\"description\":\"Pay the rent\",\"dueDate\":\"2026-02-30\",\"recurrence\":null}";
            case WRONG_TYPE:
                return "{\"title\":42,\"description\":\"Number title\",\"dueDate\":null,\"recurrence\":null}";
            case MALFORMED:
                return "Sure! Here is your task: pay rent on the first.";
            case THROWS:
                throw new LlmException("Simulated provider failure");
            case TIMEOUT:
                throw new LlmException("LLM request timed out");
            default:
                throw new IllegalStateException("Unknown fault " + fault);
        }
    }

    public synchronized int getCallCount() {
        return callCount;
    }
}
