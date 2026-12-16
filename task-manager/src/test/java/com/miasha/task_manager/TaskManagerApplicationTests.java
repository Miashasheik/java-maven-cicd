
package com.miasha.task_manager;

import com.miasha.task_manager.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TaskManagerApplicationTests {

    private TaskService taskService;

    @BeforeEach
    void setUp() {
        taskService = new TaskService();
    }

    @Test
    void shouldAddTask() {
        Task task = taskService.addTask("Learn Jenkins");

        assertEquals(1L, task.getId());
        assertEquals("Learn Jenkins", task.getTitle());
        assertFalse(task.isCompleted());
    }

    @Test
    void shouldGetAllTasks() {
        taskService.addTask("Learn Java");
        taskService.addTask("Learn Docker");

        assertEquals(2, taskService.getAllTasks().size());
    }

    @Test
    void shouldCompleteTask() {
        Task task = taskService.addTask("Learn AWS");

        taskService.completeTask(task.getId());

        assertTrue(task.isCompleted());
    }

    @Test
    void shouldDeleteTask() {
        Task task = taskService.addTask("Learn Git");

        taskService.deleteTask(task.getId());

        assertTrue(taskService.getAllTasks().isEmpty());
    }
}
