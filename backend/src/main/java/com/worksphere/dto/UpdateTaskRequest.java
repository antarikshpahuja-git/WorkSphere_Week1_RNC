package com.worksphere.dto;

import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Validated full-update payload for PUT /api/tasks/{id}.
 * - All mandatory task fields are required.
 * - assignedToId may be explicitly null to unassign the task.
 * - projectId is immutable; if supplied with a different ID, the update is rejected with 400.
 * - createdBy is never accepted or modified by client input.
 */
public record UpdateTaskRequest(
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
