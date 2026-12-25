package com.worksphere.dto;

import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;

import java.time.Instant;

public record TeamResponse(
        Long id,
        String name,
        String description,
        Long managerId,
        String managerName,
        long memberCount,
        Instant createdAt
) {
    public static TeamResponse from(TeamEntity team, long memberCount) {
        UserEntity manager = team.getManager();
        return new TeamResponse(
                team.getId(),
                team.getName(),
                team.getDescription(),
                manager != null ? manager.getId() : null,
                manager != null ? manager.getFullName() : null,
                memberCount,
                team.getCreatedAt()
        );
    }
}
