package com.worksphere.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Validated request payload for POST /api/tasks.
 */
public class CreateTaskRequest {

    @NotBlank(message = "Title is required.")
    @Size(max = 160, message = "Title must be 160 characters or fewer.")
    private String title;

    @Size(max = 1000, message = "Description must be 1000 characters or fewer.")
    private String description;

    @NotBlank(message = "Assignee (assignedTo) is required.")
    @Size(max = 120, message = "Assignee name must be 120 characters or fewer.")
    private String assignedTo;

    @Size(max = 150, message = "Project name must be 150 characters or fewer.")
    private String project;

    @NotNull(message = "Priority is required (LOW, MEDIUM, or HIGH).")
    private Priority priority;

    @NotNull(message = "Status is required (TODO, IN_PROGRESS, or DONE).")
    private TaskStatus status;

    @NotNull(message = "Due date is required in YYYY-MM-DD format.")
    private LocalDate dueDate;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAssignedTo() {
        return assignedTo;
    }

    public void setAssignedTo(String assignedTo) {
        this.assignedTo = assignedTo;
    }

    public String getProject() {
        return project;
    }

    public void setProject(String project) {
        this.project = project;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }
}
