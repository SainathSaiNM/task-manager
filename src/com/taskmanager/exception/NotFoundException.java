package com.taskmanager.exception;

/** 404: no task has the requested id. */
public class NotFoundException extends ApiException {

    private static final long serialVersionUID = 1L;

    public NotFoundException(String message) {
        super(404, "NOT_FOUND", message, null);
    }
}
