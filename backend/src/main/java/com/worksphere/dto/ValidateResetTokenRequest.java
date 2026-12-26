package com.worksphere.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Validated request body for POST /api/auth/reset-password/validate.
 * Uses POST (never GET) so reset tokens stay out of URLs and server access logs.
 */
public record ValidateResetTokenRequest(
        @NotBlank(message = "Reset token is required.")
        @Size(max = 256, message = "Reset token format is invalid.")
        String token
) {
}
