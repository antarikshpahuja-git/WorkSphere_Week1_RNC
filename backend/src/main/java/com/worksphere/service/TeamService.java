package com.worksphere.service;

import com.worksphere.dto.CreateTeamRequest;
import com.worksphere.dto.TeamMemberResponse;
import com.worksphere.dto.TeamResponse;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ConflictException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Profile("!test")
public class TeamService {

    private static final Logger log = LoggerFactory.getLogger(TeamService.class);

    private final TeamRepository teamRepository;
    private final UserRepository userRepository;

    public TeamService(TeamRepository teamRepository, UserRepository userRepository) {
        this.teamRepository = teamRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<TeamResponse> listTeams(AuthenticatedUser currentUser) {
        List<TeamEntity> teams = currentUser.getRole() == RoleName.ADMIN
                ? teamRepository.findAllWithManagerOrderByIdAsc()
                : teamRepository.findAllByManagerIdWithManager(currentUser.getId());

        if (teams.isEmpty()) {
            return List.of();
        }

        List<Long> teamIds = teams.stream().map(TeamEntity::getId).toList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : teamRepository.countMembersByTeamIds(teamIds)) {
            counts.put((Long) row[0], ((Number) row[1]).longValue());
        }

        return teams.stream()
                .map(team -> TeamResponse.from(team, counts.getOrDefault(team.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public TeamResponse getTeam(Long teamId, AuthenticatedUser currentUser) {
        TeamEntity team = teamRepository.findByIdWithManager(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        assertCanViewTeam(team, currentUser);

        long memberCount = 0L;
        for (Object[] row : teamRepository.countMembersByTeamIds(List.of(team.getId()))) {
            memberCount = ((Number) row[1]).longValue();
        }
        return TeamResponse.from(team, memberCount);
    }

    @Transactional
    public TeamResponse createTeam(CreateTeamRequest request, AuthenticatedUser currentAdmin) {
        String trimmedName = request.name().trim();
        if (teamRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new ConflictException("A team with this name already exists.");
        }

        // Consistent lock order: lock UserEntity before inserting/locking TeamEntity
        UserEntity manager = lockAndValidateManager(request.managerId());

        TeamEntity team = new TeamEntity();
        team.setName(trimmedName);
        team.setDescription(normalizeOptional(request.description()));
        team.setManager(manager);

        try {
            TeamEntity saved = teamRepository.saveAndFlush(team);
            log.info("Admin userId={} created teamId={}", currentAdmin.getId(), saved.getId());
            return TeamResponse.from(saved, 0L);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("A team with this name already exists.");
        }
    }

    @Transactional
    public TeamResponse updateTeamManager(Long teamId, Long managerId, AuthenticatedUser currentAdmin) {
        if (currentAdmin.getRole() != RoleName.ADMIN) {
            throw new AccessDeniedException("Only administrators can assign or change a team manager.");
        }

        // Preserve global lock order: users -> teams
        UserEntity manager = lockAndValidateManager(managerId);

        TeamEntity team = teamRepository.findByIdForUpdate(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        team.setManager(manager);
        TeamEntity saved = teamRepository.saveAndFlush(team);

        long memberCount = 0L;
        for (Object[] row : teamRepository.countMembersByTeamIds(List.of(saved.getId()))) {
            memberCount = ((Number) row[1]).longValue();
        }

        log.info("Admin userId={} set managerId={} on teamId={}", currentAdmin.getId(), managerId, saved.getId());
        return TeamResponse.from(saved, memberCount);
    }

    @Transactional(readOnly = true)
    public List<TeamMemberResponse> listMembers(Long teamId, AuthenticatedUser currentUser) {
        TeamEntity team = teamRepository.findByIdWithMembers(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        assertCanViewTeam(team, currentUser);

        return team.getMembers().stream()
                .sorted(Comparator.comparing(UserEntity::getId))
                .map(TeamMemberResponse::from)
                .toList();
    }

    @Transactional
    public TeamMemberResponse addMember(Long teamId, Long userId, AuthenticatedUser currentAdmin) {
        // Consistent global lock order: users -> teams (prevents deadlocks and blocks
        // concurrent user deactivation from sneaking an inactive user into team_members)
        UserEntity user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (!user.isActive()) {
            throw new BadRequestException("Only active users can be added as team members.");
        }

        TeamEntity team = teamRepository.findByIdForUpdate(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        // ID-based matching — never relies on UserEntity equals/hashCode
        boolean alreadyMember = team.getMembers().stream()
                .anyMatch(member -> userId.equals(member.getId()));
        if (alreadyMember) {
            throw new ConflictException("User is already a member of this team.");
        }

        team.getMembers().add(user);
        try {
            teamRepository.saveAndFlush(team);
            log.info("Admin userId={} added userId={} to teamId={}", currentAdmin.getId(), userId, teamId);
            return TeamMemberResponse.from(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("User is already a member of this team.");
        }
    }

    @Transactional
    public void removeMember(Long teamId, Long userId, AuthenticatedUser currentAdmin) {
        // Consistent lock order: lock user if present? Only team row is mutated here;
        // acquiring team lock safely serializes concurrent add/remove on this team.
        TeamEntity team = teamRepository.findByIdForUpdate(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        // ID-based matching — never relies on UserEntity equals/hashCode
        boolean removed = team.getMembers().removeIf(member -> userId.equals(member.getId()));
        if (!removed) {
            throw new ResourceNotFoundException("User is not a member of this team.");
        }

        teamRepository.saveAndFlush(team);
        log.info("Admin userId={} removed userId={} from teamId={}", currentAdmin.getId(), userId, teamId);
    }

    private UserEntity lockAndValidateManager(Long managerId) {
        if (managerId == null) {
            return null;
        }
        UserEntity manager = userRepository.findByIdForUpdate(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Manager user not found."));
        if (!manager.isActive()) {
            throw new BadRequestException("Assigned manager account must be active.");
        }
        if (manager.getRole().getName() != RoleName.MANAGER) {
            throw new BadRequestException("Assigned manager must have the MANAGER role.");
        }
        return manager;
    }

    private void assertCanViewTeam(TeamEntity team, AuthenticatedUser currentUser) {
        if (currentUser.getRole() == RoleName.ADMIN) {
            return;
        }
        if (currentUser.getRole() == RoleName.MANAGER) {
            UserEntity manager = team.getManager();
            if (manager != null && currentUser.getId().equals(manager.getId())) {
                return;
            }
        }
        throw new AccessDeniedException("You do not have permission to access this team.");
    }

    private static String normalizeOptional(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
