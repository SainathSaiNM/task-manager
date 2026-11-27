package com.taskmanager.parser;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Offline breakdown: splits the description (or, failing that, the title)
 * on commas and the word "and".
 *
 * "Buy milk, eggs and bread" -> "Buy milk", "Eggs", "Bread"
 */
public class RuleBasedBreakdownStrategy implements BreakdownStrategy {

    @Override
    public List<TaskRequest> breakDown(Task task) {
        List<String> parts = split(task.getDescription());
        if (parts.size() < 2) {
            parts = split(task.getTitle());
        }

        List<TaskRequest> requests = new ArrayList<>();
        for (String part : parts) {
            String title = Character.toUpperCase(part.charAt(0)) + part.substring(1);
            requests.add(new TaskRequest(title, "Part of \"" + task.getTitle() + "\"", "false", null, null));
        }
        return requests;
    }

    private static List<String> split(String text) {
        List<String> parts = new ArrayList<>();
        if (text == null) {
            return parts;
        }
        for (String piece : text.split(",|\\band\\b")) {
            String trimmed = piece.trim();
            while (trimmed.endsWith(".")) {
                trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
            }
            if (!trimmed.isEmpty()) {
                parts.add(trimmed);
            }
        }
        return parts;
    }
}
