package com.worksphere.dto;

import com.worksphere.entity.ThemePreference;
import jakarta.validation.constraints.NotNull;

/**
 * Request body for PATCH /api/profile/preferences.
 */
public record UpdateThemePreferenceRequest(
        @NotNull(message = "Theme preference is required (LIGHT, DARK, or SYSTEM).")
        ThemePreference themePreference
) {
}
