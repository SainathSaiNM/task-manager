package com.taskmanager.parser;

/**
 * Test double: returns fixed replies instead of calling a real model, and counts calls.
 * Given several replies, it returns them in order and then keeps repeating the last one.
 */
public class FakeLlmClient implements LlmClient {

    private final String[] replies;
    private int callCount = 0;

    public FakeLlmClient(String... replies) {
        if (replies.length == 0) {
            throw new IllegalArgumentException("at least one reply is required");
        }
        this.replies = replies;
    }

    @Override
    public synchronized String complete(String prompt) {
        String reply = replies[Math.min(callCount, replies.length - 1)];
        callCount++;
        return reply;
    }

    public synchronized int getCallCount() {
        return callCount;
    }
}
