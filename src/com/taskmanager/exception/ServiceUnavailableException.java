package com.taskmanager.exception;

/** 503: an AI feature was requested but LLM_API_KEY is not configured. */
public class ServiceUnavailableException extends ApiException {

    private static final long serialVersionUID = 1L;

    public ServiceUnavailableException(String message) {
        super(503, "SERVICE_UNAVAILABLE", message, null);
    }
}
