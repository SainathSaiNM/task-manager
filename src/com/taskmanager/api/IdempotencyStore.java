package com.taskmanager.api;

import com.taskmanager.exception.ConflictException;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Remembers the response for each idempotency key so that a retried request
 * never creates a duplicate. Written as a Singleton (one shared store).
 *
 * Rules:
 *   - same key + same request      -> return the stored response, run nothing
 *   - same key + different request -> 422 IDEMPOTENCY_CONFLICT
 *   - only successful responses are stored, so a client can fix bad input
 *     and retry with the same key
 *
 * Thread safety: execute() is synchronized, so two threads using the same key
 * at the same moment cannot both run the operation. The trade-off is that all
 * idempotent calls run one at a time, which is fine for an in-memory demo.
 */
public final class IdempotencyStore {

    private static final IdempotencyStore INSTANCE = new IdempotencyStore();

    private final Map<String, StoredResponse> entries = new HashMap<>();

    private IdempotencyStore() {
    }

    public static IdempotencyStore getInstance() {
        return INSTANCE;
    }

    /**
     * @param key         idempotency key, or null to run the action without idempotency
     * @param fingerprint the request contents joined into one String
     * @param action      the real operation
     */
    public synchronized ApiResponse execute(String key, String fingerprint, Supplier<ApiResponse> action) {
        if (key == null) {
            return action.get();
        }

        StoredResponse stored = entries.get(key);
        if (stored != null) {
            if (stored.fingerprint.equals(fingerprint)) {
                return stored.response;   // replay: nothing is created, the parser is not called
            }
            return ErrorResponseFactory.from(new ConflictException(
                    "Idempotency key '" + key + "' was already used with a different request"));
        }

        ApiResponse response = action.get();
        if (response.isSuccess()) {
            entries.put(key, new StoredResponse(fingerprint, response));
        }
        return response;
    }

    public synchronized int size() {
        return entries.size();
    }

    /** Clears all keys. Needed by tests because a Singleton lives for the whole run. */
    public synchronized void clear() {
        entries.clear();
    }

    private static final class StoredResponse {
        private final String fingerprint;
        private final ApiResponse response;

        private StoredResponse(String fingerprint, ApiResponse response) {
            this.fingerprint = fingerprint;
            this.response = response;
        }
    }
}
