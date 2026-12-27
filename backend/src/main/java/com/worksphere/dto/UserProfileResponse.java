package com.worksphere.dto;

import com.worksphere.entity.AvatarPreset;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.ThemePreference;
import com.worksphere.entity.UserEntity;

public record UserProfileResponse(
        Long id,
        String fullName,
        String email,
        RoleName role,
        String jobTitle,
        String avatarUrl,
        AvatarPreset avatarPreset,
        ThemePreference themePreference
) {
    /**
     * Builds the authenticated avatar retrieval path with a rotated UUID cache-buster.
     * Returns null when no uploaded photo is configured so clients display the preset or initials.
     */
    public static String avatarUrlFor(UserEntity entity) {
        if (entity == null || entity.getId() == null || entity.getAvatarKey() == null) {
            return null;
        }
        return "/api/profile/avatar/" + entity.getId() + "?v=" + entity.getAvatarKey();
    }

    public static AvatarPreset avatarPresetFor(UserEntity entity) {
        if (entity == null) {
            return null;
        }
        return entity.getAvatarPreset() != null
                ? entity.getAvatarPreset()
                : AvatarPreset.defaultForUserId(entity.getId());
    }

    public static UserProfileResponse from(UserEntity entity) {
        return new UserProfileResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getEmail(),
                entity.getRole().getName(),
                entity.getJobTitle(),
                avatarUrlFor(entity),
                avatarPresetFor(entity),
                entity.getThemePreference() != null ? entity.getThemePreference() : ThemePreference.LIGHT
        );
    }
}
