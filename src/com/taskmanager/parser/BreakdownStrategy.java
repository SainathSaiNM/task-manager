package com.taskmanager.parser;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskRequest;

import java.util.List;

/**
 * Strategy interface: splits a big task into subtask requests.
 * Implementations: LlmBreakdownStrategy and RuleBasedBreakdownStrategy.
 * The returned requests are NOT trusted; TaskService validates every one before saving any.
 */
public interface BreakdownStrategy {

    List<TaskRequest> breakDown(Task task);
}
