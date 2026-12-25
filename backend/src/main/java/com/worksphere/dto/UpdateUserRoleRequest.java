package com.worksphere.dto;

import com.worksphere.entity.RoleName;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleRequest(
        @NotNull(message = "Role is required (ADMIN, MANAGER, or EMPLOYEE).")
        RoleName role
) {
}
