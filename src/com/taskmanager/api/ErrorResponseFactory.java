package com.taskmanager.api;

import com.taskmanager.exception.ApiException;
import com.taskmanager.exception.FieldIssue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Factory: the ONLY place the error shape is built, so every error looks the same:
 *
 * {"error":{"code":"VALIDATION_ERROR","message":"Validation failed",
 *           "details":[{"field":"title","issue":"must not be empty"}]}}
 */
public final class ErrorResponseFactory {

    private ErrorResponseFactory() {
        // static factory methods only
    }

    public static ApiResponse from(ApiException e) {
        return build(e.getStatus(), e.getCode(), e.getMessage(), e.getDetails());
    }

    /** For bugs we did not expect: same shape, status 500, no internal details leaked. */
    public static ApiResponse internalError() {
        return build(500, "INTERNAL_ERROR", "An unexpected error occurred", List.of());
    }

    private static ApiResponse build(int status, String code, String message, List<FieldIssue> details) {
        List<Map<String, Object>> detailList = new ArrayList<>();
        for (FieldIssue issue : details) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("field", issue.getField());
            item.put("issue", issue.getIssue());
            detailList.add(item);
        }

        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", String.valueOf(code));               // always a string
        error.put("message", message == null ? "" : message);  // always a string
        error.put("details", detailList);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", error);
        return new ApiResponse(status, body);
    }
}
