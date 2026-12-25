package com.worksphere.service;

import com.worksphere.dto.CreateProjectRequest;
import com.worksphere.dto.ProjectResponse;
import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.ProjectStatus;
import com.worksphere.entity.RoleEntity;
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
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectServiceTest {

    private static UserEntity user(Long id, String name, RoleName role) {
        UserEntity u = new UserEntity();
        ReflectionTestUtils.setField(u, "id", id);
        u.setFullName(name);
        u.setEmail(name.toLowerCase().replace(" ", ".") + "@worksphere.local");
        u.setPasswordHash("$2a$12$hidden");
        u.setRole(new RoleEntity(role, role.name()));
        u.setActive(true);
        return u;
    }

    private static TeamEntity team(Long id, String name, UserEntity manager) {
        TeamEntity t = new TeamEntity();
        ReflectionTestUtils.setField(t, "id", id);
        t.setName(name);
        t.setManager(manager);
        return t;
    }

    private static ProjectEntity project(Long id, String name, TeamEntity team) {
        ProjectEntity p = new ProjectEntity();
        ReflectionTestUtils.setField(p, "id", id);
        p.setName(name);
        p.setTeam(team);
        p.setStatus(ProjectStatus.ACTIVE);
        p.setProgress(0);
        return p;
    }

    @Test
    void listProjectsDelegatesToRoleScopedQueries() {
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        TeamRepository teamRepo = mock(TeamRepository.class);
        TaskJpaRepository taskRepo = mock(TaskJpaRepository.class);

        UserEntity admin = user(1L, "Admin", RoleName.ADMIN);
        UserEntity mgr = user(2L, "Mgr", RoleName.MANAGER);
        UserEntity emp = user(3L, "Emp", RoleName.EMPLOYEE);

        TeamEntity t1 = team(10L, "Core", mgr);
        ProjectEntity p1 = project(100L, "Portal", t1);

        when(projectRepo.findAllWithTeamOrderByIdAsc()).thenReturn(List.of(p1));
        when(projectRepo.findAllByManagerIdWithTeam(2L)).thenReturn(List.of(p1));
        when(projectRepo.findAllByAssignedEmployeeIdWithTeam(3L)).thenReturn(List.of());

        ProjectService service = new ProjectService(projectRepo, teamRepo, taskRepo);

        assertThat(service.listProjects(new AuthenticatedUser(admin))).hasSize(1);
        assertThat(service.listProjects(new AuthenticatedUser(mgr))).hasSize(1);
        assertThat(service.listProjects(new AuthenticatedUser(emp))).isEmpty();

        verify(projectRepo).findAllWithTeamOrderByIdAsc();
        verify(projectRepo).findAllByManagerIdWithTeam(2L);
        verify(projectRepo).findAllByAssignedEmployeeIdWithTeam(3L);
    }

    @Test
    void getProjectEnforcesManagerOwnershipAndEmployeeTaskAssignment() {
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        TaskJpaRepository taskRepo = mock(TaskJpaRepository.class);

        UserEntity admin = user(1L, "Admin", RoleName.ADMIN);
        UserEntity mgrA = user(2L, "Mgr A", RoleName.MANAGER);
        UserEntity mgrB = user(3L, "Mgr B", RoleName.MANAGER);
        UserEntity emp = user(4L, "Emp", RoleName.EMPLOYEE);

        TeamEntity teamA = team(10L, "Team A", mgrA);
        TeamEntity unassigned = team(11L, "Unassigned", null);
        ProjectEntity projA = project(100L, "Proj A", teamA);
        ProjectEntity projUnassigned = project(101L, "Proj U", unassigned);

        when(projectRepo.findByIdWithTeam(100L)).thenReturn(Optional.of(projA));
        when(projectRepo.findByIdWithTeam(101L)).thenReturn(Optional.of(projUnassigned));
        when(taskRepo.existsByProject_IdAndAssignedTo_Id(100L, 4L)).thenReturn(true);
        when(taskRepo.existsByProject_IdAndAssignedTo_Id(101L, 4L)).thenReturn(false);

        ProjectService service = new ProjectService(projectRepo, mock(TeamRepository.class), taskRepo);

        assertThat(service.getProject(100L, new AuthenticatedUser(admin)).id()).isEqualTo(100L);
        assertThat(service.getProject(100L, new AuthenticatedUser(mgrA)).id()).isEqualTo(100L);
        assertThat(service.getProject(100L, new AuthenticatedUser(emp)).id()).isEqualTo(100L);

        assertThatThrownBy(() -> service.getProject(100L, new AuthenticatedUser(mgrB)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getProject(101L, new AuthenticatedUser(mgrA)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getProject(101L, new AuthenticatedUser(emp)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createProjectLocksTeamDefaultsValuesAndChecksOwnership() {
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserEntity mgrA = user(2L, "Mgr A", RoleName.MANAGER);
        UserEntity mgrB = user(3L, "Mgr B", RoleName.MANAGER);
        UserEntity emp = user(4L, "Emp", RoleName.EMPLOYEE);

        TeamEntity teamA = team(10L, "Team A", mgrA);
        when(teamRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(teamA));
        when(projectRepo.existsByTeam_IdAndNameIgnoreCase(10L, "New Project")).thenReturn(false);
        when(projectRepo.saveAndFlush(any(ProjectEntity.class))).thenAnswer(inv -> {
            ProjectEntity p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", 200L);
            return p;
        });

        ProjectService service = new ProjectService(projectRepo, teamRepo, mock(TaskJpaRepository.class));

        ProjectResponse res = service.createProject(
                new CreateProjectRequest(10L, "  New Project  ", null, null, null, null, null),
                new AuthenticatedUser(mgrA)
        );
        assertThat(res.id()).isEqualTo(200L);
        assertThat(res.name()).isEqualTo("New Project");
        assertThat(res.status()).isEqualTo(ProjectStatus.ACTIVE);
        assertThat(res.progress()).isZero();

        // Confirm team row locked BEFORE checking duplicates or saving project
        InOrder order = inOrder(teamRepo, projectRepo);
        order.verify(teamRepo).findByIdForUpdate(10L);
        order.verify(projectRepo).existsByTeam_IdAndNameIgnoreCase(10L, "New Project");
        order.verify(projectRepo).saveAndFlush(any(ProjectEntity.class));

        // Other manager & employee denied
        assertThatThrownBy(() -> service.createProject(
                new CreateProjectRequest(10L, "Steal", null, null, null, null, null),
                new AuthenticatedUser(mgrB)
        )).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.createProject(
                new CreateProjectRequest(10L, "Emp Project", null, null, null, null, null),
                new AuthenticatedUser(emp)
        )).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createProjectValidatesTeamDuplicateDateRangeProgressAndDataIntegrity() {
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN);
        TeamEntity teamA = team(10L, "Team A", null);

        when(teamRepo.findByIdForUpdate(999L)).thenReturn(Optional.empty());
        when(teamRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(teamA));
        when(projectRepo.existsByTeam_IdAndNameIgnoreCase(10L, "Dup")).thenReturn(true);
        when(projectRepo.existsByTeam_IdAndNameIgnoreCase(10L, "Ok")).thenReturn(false);
        when(projectRepo.existsByTeam_IdAndNameIgnoreCase(10L, "Race")).thenReturn(false);
        when(projectRepo.saveAndFlush(any(ProjectEntity.class))).thenThrow(new DataIntegrityViolationException("uq"));

        ProjectService service = new ProjectService(projectRepo, teamRepo, mock(TaskJpaRepository.class));

        assertThatThrownBy(() -> service.createProject(
                new CreateProjectRequest(999L, "Missing", null, null, null, null, null),
                new AuthenticatedUser(admin)
        )).isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> service.createProject(
                new CreateProjectRequest(10L, "Dup", null, null, null, null, null),
                new AuthenticatedUser(admin)
        )).isInstanceOf(ConflictException.class);

        assertThatThrownBy(() -> service.createProject(
                new CreateProjectRequest(10L, "Ok", null, null, 105, null, null),
                new AuthenticatedUser(admin)
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.createProject(
                new CreateProjectRequest(10L, "Ok", null, null, 10, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 1, 1)),
                new AuthenticatedUser(admin)
        )).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("End date");

        assertThatThrownBy(() -> service.createProject(
                new CreateProjectRequest(10L, "Race", null, null, 10, null, null),
                new AuthenticatedUser(admin)
        )).isInstanceOf(ConflictException.class);
    }
}
