package com.taskmanager.exception;

import java.util.List;

/**
 * Base class of every error the API knows how to report.
 * It carries the HTTP-style status, a machine-readable code and optional field details.
 * TaskApi catches this one type and turns it into the standard error shape.
 */
public abstract class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;
    @SuppressWarnings("serial") // List.copyOf returns a serializable list
    private final List<FieldIssue> details;

    protected ApiException(int status, String code, String message, List<FieldIssue> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = (details == null) ? List.of() : List.copyOf(details);
    }

    public int getStatus() { return status; }
    public String getCode() { return code; }
    public List<FieldIssue> getDetails() { return details; }
}
