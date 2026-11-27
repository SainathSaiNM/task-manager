package com.taskmanager.exception;

/** 422: the idempotency key was already used for a different request. */
public class ConflictException extends ApiException {

    private static final long serialVersionUID = 1L;

    public ConflictException(String message) {
        super(422, "IDEMPOTENCY_CONFLICT", message, null);
    }
}
