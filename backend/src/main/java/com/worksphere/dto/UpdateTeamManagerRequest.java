package com.worksphere.dto;

/**
 * Request payload for PATCH /api/teams/{id}/manager.
 * Pass managerId as null to remove (unassign) the team's current manager.
 */
public record UpdateTeamManagerRequest(
        Long managerId
) {
}
