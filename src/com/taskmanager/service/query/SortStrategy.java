package com.taskmanager.service.query;

import com.taskmanager.model.Task;

import java.util.Comparator;

/**
 * One sort order. To add a new one, write a new class that implements this interface;
 * nothing else changes (Open/Closed principle).
 */
public interface SortStrategy {

    /** Name shown in the response, e.g. "dueDate". */
    String name();

    /** Ascending order. TaskQuery reverses it when descending is requested. */
    Comparator<Task> comparator();
}
