package com.miasha.task_manager.service;

import com.miasha.task_manager.Task;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;

@Service
public class TaskService {

    private final List<Task> tasks = new ArrayList<>();
    private Long nextId = 1L;
    private static final int MAX_TASKS = 100;
    private String unusedMessage = "Testing SonarQube";
    
    public List<Task> getAllTasks() {
        return tasks;
    }

    public Task addTask(String title) {
        Task task = new Task(nextId++, title, false);
        tasks.add(task);
        return task;
    }

    public void completeTask(Long id) {
        tasks.stream()
             .filter(task -> task.getId().equals(id))
             .findFirst()
             .ifPresent(task -> task.setCompleted(true));
    }

    public void deleteTask(Long id) {
        tasks.removeIf(task -> task.getId().equals(id));   
    }

    public void testCodeQuality() {
    System.out.println("Testing SonarQube quality gate");
}

}