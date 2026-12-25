package com.worksphere.dto;

import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;

public record UserProfileResponse(
        Long id,
        String fullName,
        String email,
        RoleName role,
        String jobTitle
) {
    public static UserProfileResponse from(UserEntity entity) {
        return new UserProfileResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getEmail(),
                entity.getRole().getName(),
                entity.getJobTitle()
        );
    }
}
