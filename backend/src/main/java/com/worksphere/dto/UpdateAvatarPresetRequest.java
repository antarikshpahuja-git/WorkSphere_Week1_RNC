package com.worksphere.dto;

import com.worksphere.entity.AvatarPreset;
import jakarta.validation.constraints.NotNull;

/**
 * Request body for PATCH /api/profile/avatar/preset.
 */
public record UpdateAvatarPresetRequest(
        @NotNull(message = "Avatar preset is required (GIRL_1, GIRL_2, BOY_1, BOY_2, BOY_3, or BOY_4).")
        AvatarPreset avatarPreset
) {
}
