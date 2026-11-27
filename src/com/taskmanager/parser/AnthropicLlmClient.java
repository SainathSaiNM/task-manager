package com.taskmanager.parser;

import com.taskmanager.exception.ServiceUnavailableException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Real LlmClient that calls the Anthropic Messages API using only the JDK
 * (java.net.http, Java 11+). This plays the role of the instructor's LlmClient.
 *
 * Configuration (environment variables):
 *   LLM_API_KEY  required for AI features; if missing, calls fail with 503
 *   LLM_MODEL    optional, defaults to DEFAULT_MODEL
 *
 * To use another provider (OpenAI, Gemini), write another class that implements
 * LlmClient; nothing else has to change.
 */
public class AnthropicLlmClient implements LlmClient {

    public static final String DEFAULT_MODEL = "claude-haiku-4-5";

    private static final String ENDPOINT = "https://api.anthropic.com/v1/messages";
    private static final String API_VERSION = "2023-06-01";

    private final String apiKey;
    private final String model;
    private final Duration timeout;
    private final HttpClient http;

    /** Reads LLM_API_KEY and LLM_MODEL from the environment. Never hard-code a key. */
    public AnthropicLlmClient() {
        this(System.getenv("LLM_API_KEY"), envOrDefault("LLM_MODEL", DEFAULT_MODEL), Duration.ofSeconds(30));
    }

    public AnthropicLlmClient(String apiKey, String model, Duration timeout) {
        this.apiKey = apiKey;
        this.model = model;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String complete(String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ServiceUnavailableException("LLM_API_KEY is not set, so AI features are unavailable");
        }

        String body = "{\"model\":" + SimpleJson.quote(model)
                + ",\"max_tokens\":1024"
                + ",\"messages\":[{\"role\":\"user\",\"content\":" + SimpleJson.quote(prompt) + "}]}";

        HttpRequest request = HttpRequest.newBuilder(URI.create(ENDPOINT))
                .timeout(timeout)
                .header("x-api-key", apiKey)
                .header("anthropic-version", API_VERSION)
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new LlmException("LLM request timed out", e);
        } catch (IOException e) {
            throw new LlmException("LLM request failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("LLM request was interrupted", e);
        }

        if (response.statusCode() != 200) {
            throw new LlmException("LLM provider returned HTTP " + response.statusCode());
        }
        return extractText(response.body());
    }

    /** The reply looks like {"content":[{"type":"text","text":"..."}], ...}. */
    private static String extractText(String json) {
        try {
            Map<String, Object> root = SimpleJson.parseObject(json);
            Object content = root.get("content");
            if (content instanceof List) {
                for (Object block : (List<?>) content) {
                    if (block instanceof Map && "text".equals(((Map<?, ?>) block).get("type"))) {
                        Object text = ((Map<?, ?>) block).get("text");
                        if (text instanceof String) {
                            return (String) text;
                        }
                    }
                }
            }
        } catch (IllegalArgumentException e) {
            throw new LlmException("Could not read LLM provider response: " + e.getMessage(), e);
        }
        throw new LlmException("LLM provider response contained no text");
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
