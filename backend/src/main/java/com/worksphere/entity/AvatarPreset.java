package com.worksphere.entity;

/**
 * Controlled set of built-in selectable profile avatar presets.
 */
public enum AvatarPreset {
    GIRL_1,
    GIRL_2,
    BOY_1,
    BOY_2,
    BOY_3,
    BOY_4;

    private static final AvatarPreset[] VALUES = values();

    /**
     * Returns a stable, deterministic, gender-neutral initial preset based strictly on user ID.
     */
    public static AvatarPreset defaultForUserId(Long userId) {
        if (userId == null) {
            return GIRL_1;
        }
        int index = (int) Math.floorMod(userId, VALUES.length);
        return VALUES[index];
    }
}
