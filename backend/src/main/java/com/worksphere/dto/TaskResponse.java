package com.worksphere.dto;

import com.worksphere.entity.AvatarPreset;
import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.TaskEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Safe, backward-compatible task projection returned by /api/tasks endpoints.
 * When unassigned, assignedTo, assignedToId, assignedToAvatarUrl, and assignedToAvatarPreset are all null.
 * Never exposes password hashes, refresh tokens, tokenVersion, or raw avatar bytes.
 */
public record TaskResponse(
        Long id,
        String title,
        String description,
        String assignedTo,
        Long assignedToId,
        String project,
        Long projectId,
        Long teamId,
        Long createdById,
        String createdByName,
        Priority priority,
        TaskStatus status,
        LocalDate dueDate,
        Instant createdAt,
        Instant updatedAt,
        String assignedToAvatarUrl,
        String createdByAvatarUrl,
        AvatarPreset assignedToAvatarPreset,
        AvatarPreset createdByAvatarPreset
) {
    public static TaskResponse from(TaskEntity task) {
        UserEntity assignee = task.getAssignedTo();
        UserEntity creator = task.getCreatedBy();
        ProjectEntity project = task.getProject();

        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                assignee != null ? assignee.getFullName() : null,
                assignee != null ? assignee.getId() : null,
                project.getName(),
                project.getId(),
                project.getTeam().getId(),
                creator != null ? creator.getId() : null,
                creator != null ? creator.getFullName() : null,
                task.getPriority(),
                task.getStatus(),
                task.getDueDate(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                UserProfileResponse.avatarUrlFor(assignee),
                UserProfileResponse.avatarUrlFor(creator),
                UserProfileResponse.avatarPresetFor(assignee),
                UserProfileResponse.avatarPresetFor(creator)
        );
    }
}
