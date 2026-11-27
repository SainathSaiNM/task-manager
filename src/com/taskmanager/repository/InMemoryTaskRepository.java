package com.taskmanager.repository;

import com.taskmanager.model.Task;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stores tasks in a Map, written as a Singleton: only one instance exists,
 * so every part of the program sees the same data.
 *
 * Singleton recipe:
 *   1. private constructor      -> nobody else can call "new"
 *   2. private static INSTANCE  -> created once, when the class is loaded
 *   3. public static getInstance()
 *
 * "Eager" initialisation like this is thread-safe for free, because the JVM
 * loads a class only once. Methods are synchronized because the Map itself
 * is not thread-safe.
 */
public final class InMemoryTaskRepository implements TaskRepository {

    private static final InMemoryTaskRepository INSTANCE = new InMemoryTaskRepository();

    private final Map<Integer, Task> tasks = new LinkedHashMap<>(); // keeps insertion order
    private int nextId = 1;

    private InMemoryTaskRepository() {
    }

    public static InMemoryTaskRepository getInstance() {
        return INSTANCE;
    }

    @Override
    public synchronized Task save(Task task) {
        Task toStore = (task.getId() == 0) ? task.withId(nextId++) : task;
        tasks.put(toStore.getId(), toStore);
        return toStore;
    }

    @Override
    public synchronized Optional<Task> findById(int id) {
        return Optional.ofNullable(tasks.get(id));
    }

    @Override
    public synchronized List<Task> findAll() {
        return new ArrayList<>(tasks.values());
    }

    @Override
    public synchronized boolean delete(int id) {
        return tasks.remove(id) != null;
    }

    /**
     * Empties the store and resets ids. A Singleton keeps its data for the whole
     * program run, so tests (Step 9) need a way to start clean.
     */
    public synchronized void clear() {
        tasks.clear();
        nextId = 1;
    }
}
