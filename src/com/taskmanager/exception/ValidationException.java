package com.taskmanager.exception;

import java.util.List;

/** 400: the input breaks one or more rules. Collects every issue so one response reports them all. */
public class ValidationException extends ApiException {

    private static final long serialVersionUID = 1L;

    public ValidationException(List<FieldIssue> issues) {
        super(400, "VALIDATION_ERROR", "Validation failed", issues);
    }

    public ValidationException(String field, String issue) {
        this(List.of(new FieldIssue(field, issue)));
    }
}
