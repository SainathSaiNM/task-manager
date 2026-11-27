package com.taskmanager.parser;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Asks the model for subtasks in a fixed line format, "title|description",
 * and parses the reply with String methods.
 */
public class LlmBreakdownStrategy implements BreakdownStrategy {

    private final LlmClient client;

    public LlmBreakdownStrategy(LlmClient client) {
        this.client = client;
    }

    @Override
    public List<TaskRequest> breakDown(Task task) {
        String reply = client.complete(buildPrompt(task));
        if (reply == null) {
            throw new LlmException("Model returned an empty reply");
        }

        List<TaskRequest> requests = new ArrayList<>();
        for (String rawLine : reply.split("\\R")) {
            String line = stripBullet(rawLine.trim());
            if (line.isEmpty()) {
                continue;
            }
            int bar = line.indexOf('|');
            if (bar < 0) {
                // no separator: keep it so validation reports the missing description (-> 502)
                requests.add(new TaskRequest(line, null, "false", null, null));
            } else {
                String title = line.substring(0, bar).trim();
                String description = line.substring(bar + 1).trim();
                requests.add(new TaskRequest(title, description, "false", null, null));
            }
        }
        return requests;
    }

    /** Public so the README can show exactly what is sent to the model. */
    public static String buildPrompt(Task task) {
        return "Break the following task into 2 to 6 concrete, actionable subtasks.\n"
                + "Task title: " + task.getTitle() + "\n"
                + "Task description: " + task.getDescription() + "\n"
                + "\n"
                + "Reply with ONLY the subtasks, one per line, in exactly this format:\n"
                + "title|description\n"
                + "\n"
                + "Rules:\n"
                + "- No numbering, bullets, headings, blank lines or any other text.\n"
                + "- The title is at most 8 words; the description is one sentence.\n"
                + "- Do not use the | character anywhere except as the separator.";
    }

    /** Models often add "1." or "-" despite instructions; remove them. */
    private static String stripBullet(String line) {
        String result = line;
        if (result.startsWith("- ") || result.startsWith("* ") || result.startsWith("• ")) {
            result = result.substring(2);
        }
        int i = 0;
        while (i < result.length() && Character.isDigit(result.charAt(i))) {
            i++;
        }
        if (i > 0 && i < result.length() && (result.charAt(i) == '.' || result.charAt(i) == ')')) {
            result = result.substring(i + 1);
        }
        return result.trim();
    }
}
