package com.taskmanager.service.query;

import com.taskmanager.model.Task;

/**
 * One filtering rule. To add a new filter, write a new class that implements this
 * interface and pass it to TaskQuery.Builder.filter(...). No existing class changes
 * (Open/Closed principle).
 */
public interface TaskFilter {

    boolean matches(Task task);
}
