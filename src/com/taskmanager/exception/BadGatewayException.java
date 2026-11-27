package com.taskmanager.exception;

import java.util.List;

/** 502: the LLM failed, timed out, or returned output that did not pass validation. */
public class BadGatewayException extends ApiException {

    private static final long serialVersionUID = 1L;

    public BadGatewayException(String message) {
        this(message, null);
    }

    public BadGatewayException(String message, List<FieldIssue> details) {
        super(502, "BAD_GATEWAY", message, details);
    }
}
