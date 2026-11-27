package com.taskmanager.parser;

/**
 * Sends a prompt to a language model and returns its text reply.
 *
 * It is an interface so tests can plug in FakeLlmClient / FaultyLlmClient
 * and never need an API key or the internet.
 *
 * Implementations throw:
 *   - LlmException                 when the call fails, times out or the reply is unusable (-> 502)
 *   - ServiceUnavailableException  when no API key is configured (-> 503)
 */
public interface LlmClient {

    String complete(String prompt);
}
