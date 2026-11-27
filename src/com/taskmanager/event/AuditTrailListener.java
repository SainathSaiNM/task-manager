package com.taskmanager.event;

import com.taskmanager.model.Task;

import java.util.LinkedHashMap;
import java.util.Map;

/** Counts how many times each event type happened. */
public class AuditTrailListener implements TaskEventListener {

    private final Map<String, Integer> counts = new LinkedHashMap<>();

    @Override
    public synchronized void onEvent(String eventType, Task task) {
        counts.merge(eventType, 1, Integer::sum);
    }

    public synchronized int getCount(String eventType) {
        return counts.getOrDefault(eventType, 0);
    }

    public synchronized Map<String, Integer> getCounts() {
        return new LinkedHashMap<>(counts);
    }
}
