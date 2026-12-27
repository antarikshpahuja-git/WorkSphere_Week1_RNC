package com.worksphere.dto;

import com.worksphere.entity.AvatarPreset;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;

import java.time.Instant;

/**
 * Safe user representation returned by /api/admin/users endpoints.
 * Never exposes password hashes, refresh tokens, tokenVersion, or raw avatar bytes.
 */
public record AdminUserResponse(
        Long id,
        String fullName,
        String email,
        RoleName role,
        String jobTitle,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        String avatarUrl,
        AvatarPreset avatarPreset
) {
    public static AdminUserResponse from(UserEntity entity) {
        return new AdminUserResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getEmail(),
                entity.getRole().getName(),
                entity.getJobTitle(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                UserProfileResponse.avatarUrlFor(entity),
                UserProfileResponse.avatarPresetFor(entity)
        );
    }
}
