package com.worksphere.dto;

import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;

/**
 * Safe team-member projection returned by /api/teams/{id}/members.
 * Never exposes password hashes, refresh tokens, or tokenVersion.
 */
public record TeamMemberResponse(
        Long id,
        String fullName,
        String email,
        RoleName role,
        String jobTitle,
        boolean active
) {
    public static TeamMemberResponse from(UserEntity user) {
        return new TeamMemberResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole().getName(),
                user.getJobTitle(),
                user.isActive()
        );
    }
}
