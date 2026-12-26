package com.worksphere.dto;

import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.ProjectStatus;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Safe project projection returned by /api/projects endpoints.
 * Never exposes password hashes, refresh tokens, or tokenVersion.
 */
public record ProjectResponse(
        Long id,
        String name,
        String description,
        Long teamId,
        String teamName,
        Long managerId,
        String managerName,
        ProjectStatus status,
        int progress,
        LocalDate startDate,
        LocalDate endDate,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProjectResponse from(ProjectEntity project) {
        return from(project, project.getProgress());
    }

    public static ProjectResponse from(ProjectEntity project, int computedProgress) {
        TeamEntity team = project.getTeam();
        UserEntity manager = team.getManager();
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                team.getId(),
                team.getName(),
                manager != null ? manager.getId() : null,
                manager != null ? manager.getFullName() : null,
                project.getStatus(),
                computedProgress,
                project.getStartDate(),
                project.getEndDate(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }
}
