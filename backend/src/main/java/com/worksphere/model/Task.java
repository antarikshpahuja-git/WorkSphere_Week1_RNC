package com.worksphere.model;

import java.time.LocalDate;

/**
 * Core Task model matching the Week 1 REST API contract (docs/ARCHITECTURE.md)
 * and mapping cleanly to the designed MySQL `tasks` table (docs/DATABASE_DESIGN.md).
 */
public class Task {

    private Long id;
    private String title;
    private String description;
    private String assignedTo;
    private String project;
    private Priority priority;
    private TaskStatus status;
    private LocalDate dueDate;

    public Task() {
    }

    public Task(
            Long id,
            String title,
            String description,
            String assignedTo,
            String project,
            Priority priority,
            TaskStatus status,
            LocalDate dueDate
    ) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.assignedTo = assignedTo;
        this.project = project;
        this.priority = priority;
        this.status = status;
        this.dueDate = dueDate;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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
