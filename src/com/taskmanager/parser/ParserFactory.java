package com.taskmanager.parser;

/**
 * Factory that decides WHICH strategy to use, so TaskService never has to.
 *
 *   Mode.AUTO        -> LLM versions if LLM_API_KEY is set, otherwise rule-based
 *   Mode.LLM         -> always LLM versions (missing key -> 503 when used)
 *   Mode.RULE_BASED  -> always offline versions
 *
 * Tests plug FakeLlmClient / FaultyLlmClient in through the same methods.
 */
public final class ParserFactory {

    public enum Mode { AUTO, LLM, RULE_BASED }

    private ParserFactory() {
    }

    public static TaskParser createParser(Mode mode, LlmClient client) {
        return resolve(mode) == Mode.LLM ? new LlmTaskParser(client) : new RuleBasedTaskParser();
    }

    public static BreakdownStrategy createBreakdownStrategy(Mode mode, LlmClient client) {
        return resolve(mode) == Mode.LLM ? new LlmBreakdownStrategy(client) : new RuleBasedBreakdownStrategy();
    }

    /** The real client; reads LLM_API_KEY from the environment. */
    public static LlmClient defaultClient() {
        return new AnthropicLlmClient();
    }

    public static boolean hasApiKey() {
        String key = System.getenv("LLM_API_KEY");
        return key != null && !key.isBlank();
    }

    private static Mode resolve(Mode mode) {
        if (mode == null || mode == Mode.AUTO) {
            return hasApiKey() ? Mode.LLM : Mode.RULE_BASED;
        }
        return mode;
    }
}
