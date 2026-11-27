package com.taskmanager.api;

import java.util.Collection;
import java.util.Map;

/**
 * What every TaskApi method returns - our stand-in for an HTTP response.
 *
 * The brief says the instructor supplies this class; this is a compatible version
 * with the same idea: a status code plus a JSON-style body and a toJson() helper.
 *
 * body is a "JSON-style" object built from Map, List, String, Number, Boolean and null.
 */
public final class ApiResponse {

    private final int status;
    private final Object body;

    public ApiResponse(int status, Object body) {
        this.status = status;
        this.body = body;
    }

    public int getStatus() { return status; }
    public Object getBody() { return body; }

    /** True for 2xx statuses. Idempotency stores only successful responses. */
    public boolean isSuccess() {
        return status >= 200 && status < 300;
    }

    /** Converts the body to a JSON string. */
    public String toJson() {
        StringBuilder sb = new StringBuilder();
        writeValue(body, sb);
        return sb.toString();
    }

    @Override
    public String toString() {
        return "HTTP " + status + " " + toJson();
    }

    // ---------- tiny JSON writer ----------

    private static void writeValue(Object value, StringBuilder sb) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            writeString((String) value, sb);
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!first) sb.append(',');
                writeString(String.valueOf(entry.getKey()), sb);
                sb.append(':');
                writeValue(entry.getValue(), sb);
                first = false;
            }
            sb.append('}');
        } else if (value instanceof Collection) {
            sb.append('[');
            boolean first = true;
            for (Object item : (Collection<?>) value) {
                if (!first) sb.append(',');
                writeValue(item, sb);
                first = false;
            }
            sb.append(']');
        } else {
            writeString(value.toString(), sb); // enums, dates, anything else
        }
    }

    private static void writeString(String s, StringBuilder sb) {
        sb.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n");  break;
                case '\r': sb.append("\\r");  break;
                case '\t': sb.append("\\t");  break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }
}
