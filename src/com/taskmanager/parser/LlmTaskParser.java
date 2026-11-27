package com.taskmanager.parser;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Map;

/** TaskParser that asks a language model to convert the sentence into JSON. */
public class LlmTaskParser implements TaskParser {

    private final LlmClient client;

    public LlmTaskParser(LlmClient client) {
        this.client = client;
    }

    @Override
    public ParsedTask parse(String text, String today) {
        String reply = client.complete(buildPrompt(text, today));

        Map<String, Object> json;
        try {
            json = SimpleJson.parseObject(SimpleJson.extractObject(reply));
        } catch (IllegalArgumentException e) {
            throw new LlmException("Model reply was not valid JSON: " + e.getMessage());
        }

        return new ParsedTask(
                readString(json, "title"),
                readString(json, "description"),
                readString(json, "dueDate"),
                readString(json, "recurrence"));
    }

    /** Public so the README can show exactly what is sent to the model. */
    public static String buildPrompt(String text, String today) {
        return "You convert a task written in plain English into JSON.\n"
                + "Today's date is " + today + " (" + dayOfWeek(today) + ").\n"
                + "\n"
                + "Reply with ONLY a JSON object, with no markdown and no explanation, using exactly these fields:\n"
                + "{\"title\": string, \"description\": string, \"dueDate\": string or null, \"recurrence\": string or null}\n"
                + "\n"
                + "Rules:\n"
                + "- title: a short imperative summary of at most 8 words, for example \"Pay rent\".\n"
                + "- description: one sentence with the details; if there are none, repeat the request.\n"
                + "- dueDate: the next date the task is due, as YYYY-MM-DD, worked out from today's date. "
                + "Use null if no date is mentioned.\n"
                + "- recurrence: one of \"DAILY\", \"WEEKLY\", \"MONTHLY\", \"YEARLY\", or null if it does not repeat.\n"
                + "- Do not invent details that are not in the request.\n"
                + "\n"
                + "Request: \"\"\"" + text + "\"\"\"";
    }

    /** Missing or null -> null; a non-string value (e.g. a number) is a wrong type -> LlmException. */
    private static String readString(Map<String, Object> json, String field) {
        Object value = json.get(field);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String)) {
            throw new LlmException("Model returned a non-string value for '" + field + "'");
        }
        return (String) value;
    }

    private static String dayOfWeek(String today) {
        try {
            return LocalDate.parse(today).getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        } catch (RuntimeException e) {
            return "unknown day";
        }
    }
}
