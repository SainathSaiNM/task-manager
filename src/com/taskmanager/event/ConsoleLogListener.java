package com.taskmanager.event;

import com.taskmanager.model.Task;

/** Prints one line per event. */
public class ConsoleLogListener implements TaskEventListener {

    @Override
    public void onEvent(String eventType, Task task) {
        System.out.println("  [event] " + eventType + " task #" + task.getId() + " \"" + task.getTitle() + "\"");
    }
}
