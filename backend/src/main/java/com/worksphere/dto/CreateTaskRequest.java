package com.worksphere.dto;

import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Validated payload for POST /api/tasks.
 * createdBy is never accepted from client input; it is derived from the authenticated principal.
 */
public record CreateTaskRequest(
        @NotNull(message = "projectId is required.")
        Long projectId,

        Long assignedToId,

        @NotBlank(message = "Title is required.")
        @Size(max = 160, message = "Title must be 160 characters or fewer.")
        String title,

        @Size(max = 4000, message = "Description must be 4000 characters or fewer.")
        String description,

        @NotNull(message = "Priority is required (LOW, MEDIUM, or HIGH).")
        Priority priority,

        @NotNull(message = "Status is required (TODO, IN_PROGRESS, or DONE).")
        TaskStatus status,

        @NotNull(message = "Due date is required in YYYY-MM-DD format.")
        LocalDate dueDate
) {
}
