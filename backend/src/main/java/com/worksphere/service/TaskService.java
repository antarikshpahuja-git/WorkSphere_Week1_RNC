package com.worksphere.service;

import com.worksphere.model.CreateTaskRequest;
import com.worksphere.model.Task;
import com.worksphere.repository.TaskRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TaskService {

    private final TaskRepository taskRepository;

    public TaskService(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    public List<Task> getAllTasks() {
        return taskRepository.findAll();
    }

    public Task createTask(CreateTaskRequest request) {
        String description = request.getDescription() == null
                ? ""
                : request.getDescription().trim();
        String project = (request.getProject() == null || request.getProject().isBlank())
                ? "General Workspace"
                : request.getProject().trim();

        Task task = new Task(
                null,
                request.getTitle().trim(),
                description,
                request.getAssignedTo().trim(),
                project,
                request.getPriority(),
                request.getStatus(),
                request.getDueDate()
        );

        return taskRepository.save(task);
    }
}
