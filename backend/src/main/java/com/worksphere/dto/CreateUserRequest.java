package com.worksphere.dto;

import com.worksphere.entity.RoleName;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Validated request body for POST /api/admin/users.
 * Intentionally omits id, active, tokenVersion, and createdBy fields.
 */
public record CreateUserRequest(
        @NotBlank(message = "Full name is required.")
        @Size(max = 120, message = "Full name must be 120 characters or fewer.")
        String fullName,

        @NotBlank(message = "Email is required.")
        @Email(message = "Please provide a valid email address.")
        @Size(max = 180, message = "Email must be 180 characters or fewer.")
        String email,

        @NotBlank(message = "Password is required.")
        @Size(min = 12, max = 200, message = "Password must be between 12 and 200 characters.")
        String password,

        @NotNull(message = "Role is required (ADMIN, MANAGER, or EMPLOYEE).")
        RoleName role,

        @Size(max = 100, message = "Job title must be 100 characters or fewer.")
        String jobTitle
) {
}
