package com.worksphere.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Validated request body for POST /api/auth/reset-password.
 * Password constraints match the existing account password policy (12–200 characters).
 */
public record ResetPasswordRequest(
        @NotBlank(message = "Reset token is required.")
        @Size(max = 256, message = "Reset token format is invalid.")
        String token,

        @NotBlank(message = "New password is required.")
        @Size(min = 12, max = 200, message = "Password must be between 12 and 200 characters.")
        String newPassword
) {
}
