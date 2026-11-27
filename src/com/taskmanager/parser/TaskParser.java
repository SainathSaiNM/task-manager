package com.taskmanager.parser;

/**
 * Strategy interface: turns plain English into a ParsedTask.
 *
 * Implementations: LlmTaskParser (uses a model) and RuleBasedTaskParser (offline).
 * TaskService only knows this interface, so a new parser can be plugged in
 * without changing the service.
 */
public interface TaskParser {

    /**
     * @param text  the user's sentence, e.g. "Remind me to pay rent on the 1st of every month"
     * @param today today's date as YYYY-MM-DD, so relative dates like "tomorrow" can be resolved
     * @return the extracted fields (never trusted; the caller validates them)
     * @throws LlmException or any RuntimeException if parsing fails (mapped to 502)
     */
    ParsedTask parse(String text, String today);
}
