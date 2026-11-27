package com.taskmanager.repository;

import com.taskmanager.model.Task;

import java.util.List;
import java.util.Optional;

/**
 * Storage contract. The service depends on THIS interface, not on a concrete class
 * (Dependency Inversion). Tomorrow you could add a JdbcTaskRepository for MySQL
 * and the service would not change.
 */
public interface TaskRepository {

    /** Saves a task. If its id is 0 a new id is assigned. Returns the stored task. */
    Task save(Task task);

    /** Optional.empty() when no task has this id - forces the caller to handle "not found". */
    Optional<Task> findById(int id);

    /** All tasks in insertion order. Returns a copy, so callers can't change the store. */
    List<Task> findAll();

    /** Returns true if something was deleted. */
    boolean delete(int id);
}
