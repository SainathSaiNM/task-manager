package com.taskmanager.event;

import com.taskmanager.model.Task;

/**
 * Observer: anything that wants to react to task changes implements this and
 * registers with TaskService.addListener(). The service does not know what listeners do.
 */
public interface TaskEventListener {

    /**
     * @param eventType one of the constants in TaskEventType
     * @param task      the task after the change (for DELETED, the task that was removed)
     */
    void onEvent(String eventType, Task task);
}
