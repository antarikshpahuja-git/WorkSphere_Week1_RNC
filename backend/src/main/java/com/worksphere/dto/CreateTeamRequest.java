package com.worksphere.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTeamRequest(
        @NotBlank(message = "Team name is required.")
        @Size(max = 100, message = "Team name must be 100 characters or fewer.")
        String name,

        @Size(max = 255, message = "Description must be 255 characters or fewer.")
        String description,

        Long managerId
) {
}
