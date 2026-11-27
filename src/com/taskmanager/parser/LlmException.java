package com.taskmanager.parser;

/** The model call failed, timed out, or returned something we cannot read. Mapped to 502. */
public class LlmException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
