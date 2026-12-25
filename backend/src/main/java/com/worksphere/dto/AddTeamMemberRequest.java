package com.worksphere.dto;

import jakarta.validation.constraints.NotNull;

public record AddTeamMemberRequest(
        @NotNull(message = "userId is required.")
        Long userId
) {
}
