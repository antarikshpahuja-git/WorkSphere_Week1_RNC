package com.worksphere.dto;

import com.worksphere.model.TaskStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Dedicated status-only update payload for PATCH /api/tasks/{id}/status.
 * Ensures employees can change only the status of their own assigned tasks.
 */
public record UpdateTaskStatusRequest(
        @NotNull(message = "Status is required (TODO, IN_PROGRESS, or DONE).")
        TaskStatus status
) {
}
