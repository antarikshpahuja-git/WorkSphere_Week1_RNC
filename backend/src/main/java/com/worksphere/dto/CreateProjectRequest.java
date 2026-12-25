package com.worksphere.dto;

import com.worksphere.entity.ProjectStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateProjectRequest(
        @NotNull(message = "teamId is required.")
        Long teamId,

        @NotBlank(message = "Project name is required.")
        @Size(max = 150, message = "Project name must be 150 characters or fewer.")
        String name,

        @Size(max = 4000, message = "Description must be 4000 characters or fewer.")
        String description,

        ProjectStatus status,

        @Min(value = 0, message = "Progress must be between 0 and 100.")
        @Max(value = 100, message = "Progress must be between 0 and 100.")
        Integer progress,

        LocalDate startDate,

        LocalDate endDate
) {
}
