package com.worksphere.service;

import com.worksphere.dto.CreateProjectRequest;
import com.worksphere.dto.ProjectResponse;
import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.ProjectStatus;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ConflictException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.repository.ProjectRepository;
import com.worksphere.repository.TaskJpaRepository;
import com.worksphere.repository.TeamRepository;
import com.worksphere.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Profile("!test")
public class ProjectService {

    private static final Logger log = LoggerFactory.getLogger(ProjectService.class);

    private final ProjectRepository projectRepository;
    private final TeamRepository teamRepository;
    private final TaskJpaRepository taskJpaRepository;

    public ProjectService(
            ProjectRepository projectRepository,
            TeamRepository teamRepository,
            TaskJpaRepository taskJpaRepository
    ) {
        this.projectRepository = projectRepository;
        this.teamRepository = teamRepository;
        this.taskJpaRepository = taskJpaRepository;
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects(AuthenticatedUser currentUser) {
        List<ProjectEntity> projects = switch (currentUser.getRole()) {
            case ADMIN -> projectRepository.findAllWithTeamOrderByIdAsc();
            case MANAGER -> projectRepository.findAllByManagerIdWithTeam(currentUser.getId());
            case EMPLOYEE -> projectRepository.findAllByAssignedEmployeeIdWithTeam(currentUser.getId());
        };
        return projects.stream()
                .map(ProjectResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(Long projectId, AuthenticatedUser currentUser) {
        ProjectEntity project = projectRepository.findByIdWithTeam(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));

        assertCanViewProject(project, currentUser);
        return ProjectResponse.from(project);
    }

    @Transactional
    public ProjectResponse createProject(CreateProjectRequest request, AuthenticatedUser currentUser) {
        if (currentUser.getRole() != RoleName.ADMIN && currentUser.getRole() != RoleName.MANAGER) {
            throw new AccessDeniedException("You do not have permission to create projects.");
        }

        // Lock team row before checking ownership and creating the project (consistent teams -> projects order)
        TeamEntity team = teamRepository.findByIdForUpdate(request.teamId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        if (currentUser.getRole() == RoleName.MANAGER) {
            assertManagerOwnsTeam(team, currentUser.getId());
        }

        String trimmedName = request.name().trim();
        if (projectRepository.existsByTeam_IdAndNameIgnoreCase(team.getId(), trimmedName)) {
            throw new ConflictException("A project with this name already exists in the selected team.");
        }

        int progress = request.progress() == null ? 0 : request.progress();
        if (progress < 0 || progress > 100) {
            throw new BadRequestException("Progress must be between 0 and 100.");
        }

        if (request.startDate() != null && request.endDate() != null
                && request.endDate().isBefore(request.startDate())) {
            throw new BadRequestException("End date cannot be earlier than start date.");
        }

        ProjectEntity project = new ProjectEntity();
        project.setTeam(team);
        project.setName(trimmedName);
        project.setDescription(normalizeOptional(request.description()));
        project.setStatus(request.status() == null ? ProjectStatus.ACTIVE : request.status());
        project.setProgress(progress);
        project.setStartDate(request.startDate());
        project.setEndDate(request.endDate());

        try {
            ProjectEntity saved = projectRepository.saveAndFlush(project);
            log.info("User userId={} (role={}) created projectId={} in teamId={}",
                    currentUser.getId(), currentUser.getRole(), saved.getId(), team.getId());
            return ProjectResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("A project with this name already exists in the selected team.");
        }
    }

    private void assertCanViewProject(ProjectEntity project, AuthenticatedUser currentUser) {
        switch (currentUser.getRole()) {
            case ADMIN -> {
                // Full visibility
            }
            case MANAGER -> assertManagerOwnsTeam(project.getTeam(), currentUser.getId());
            case EMPLOYEE -> {
                if (!taskJpaRepository.existsByProject_IdAndAssignedTo_Id(project.getId(), currentUser.getId())) {
                    throw new AccessDeniedException("You do not have permission to access this project.");
                }
            }
        }
    }

    private static void assertManagerOwnsTeam(TeamEntity team, Long managerUserId) {
        UserEntity manager = team.getManager();
        if (manager == null || !managerUserId.equals(manager.getId())) {
            throw new AccessDeniedException("You do not have permission to access projects for this team.");
        }
    }

    private static String normalizeOptional(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
