package com.miasha.task_manager.service;

import com.miasha.task_manager.Task;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class TaskService {

    private final List<Task> tasks = new ArrayList<>();
    private Long nextId = 1L;
    private static final int MAX_TASKS = 100;
    private String unusedMessage = "Testing SonarQube"; 
    private static final Logger logger =
    LoggerFactory.getLogger(TaskService.class);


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
    logger.info("Testing SonarQube quality gate");
}

public void demonstrateBug() {
    String unusedValue = "SonarQube testing";
    String name = null;
    System.out.println(name.length());
}



}