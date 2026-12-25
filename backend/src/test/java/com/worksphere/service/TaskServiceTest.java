package com.worksphere.service;

import com.worksphere.dto.CreateTaskRequest;
import com.worksphere.dto.TaskResponse;
import com.worksphere.dto.UpdateTaskRequest;
import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TaskEntity;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;
import com.worksphere.repository.ProjectRepository;
import com.worksphere.repository.TaskJpaRepository;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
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

class TaskServiceTest {

    private static UserEntity user(Long id, String name, RoleName role, boolean active) {
        UserEntity u = new UserEntity();
        ReflectionTestUtils.setField(u, "id", id);
        u.setFullName(name);
        u.setEmail(name.toLowerCase().replace(" ", ".") + "@worksphere.local");
        u.setPasswordHash("$2a$12$hidden");
        u.setRole(new RoleEntity(role, role.name()));
        u.setActive(active);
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
        return p;
    }

    private static TaskEntity task(Long id, ProjectEntity project, UserEntity assignee, UserEntity creator) {
        TaskEntity tk = new TaskEntity();
        ReflectionTestUtils.setField(tk, "id", id);
        tk.setTitle("Original");
        tk.setDescription("Original desc");
        tk.setProject(project);
        tk.setAssignedTo(assignee);
        tk.setCreatedBy(creator);
        tk.setPriority(Priority.MEDIUM);
        tk.setStatus(TaskStatus.TODO);
        tk.setDueDate(LocalDate.of(2027, 1, 20));
        return tk;
    }

    @Test
    void listTasksDelegatesToRoleScopedQueries() {
        TaskJpaRepository taskRepo = mock(TaskJpaRepository.class);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN, true);
        UserEntity mgr = user(2L, "Mgr", RoleName.MANAGER, true);
        UserEntity emp = user(3L, "Emp", RoleName.EMPLOYEE, true);
        ProjectEntity proj = project(10L, "Portal", team(5L, "Core", mgr));
        TaskEntity tk = task(100L, proj, emp, mgr);

        when(taskRepo.findAllWithDetailsOrderByIdAsc()).thenReturn(List.of(tk));
        when(taskRepo.findAllByManagerIdWithDetails(2L)).thenReturn(List.of(tk));
        when(taskRepo.findAllByAssignedToIdWithDetails(3L)).thenReturn(List.of(tk));

        TaskService service = new TaskService(taskRepo, mock(ProjectRepository.class), mock(TeamRepository.class), mock(UserRepository.class));

        assertThat(service.listTasks(new AuthenticatedUser(admin))).hasSize(1);
        assertThat(service.listTasks(new AuthenticatedUser(mgr))).hasSize(1);
        assertThat(service.listTasks(new AuthenticatedUser(emp))).hasSize(1);
        verify(taskRepo).findAllWithDetailsOrderByIdAsc();
        verify(taskRepo).findAllByManagerIdWithDetails(2L);
        verify(taskRepo).findAllByAssignedToIdWithDetails(3L);
    }

    @Test
    void createTaskFollowsGlobalLockOrderSetsCreatorAndValidatesTeamMembership() {
        TaskJpaRepository taskRepo = mock(TaskJpaRepository.class);
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserRepository userRepo = mock(UserRepository.class);

        UserEntity mgr = user(2L, "Mgr", RoleName.MANAGER, true);
        UserEntity emp = user(3L, "Emp", RoleName.EMPLOYEE, true);
        TeamEntity t = team(5L, "Core", mgr);
        ProjectEntity p = project(10L, "Portal", t);

        when(projectRepo.findTeamIdByProjectId(10L)).thenReturn(Optional.of(5L));
        when(userRepo.findByIdForUpdate(3L)).thenReturn(Optional.of(emp));
        when(teamRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(t));
        when(projectRepo.findByIdWithTeam(10L)).thenReturn(Optional.of(p));
        when(teamRepo.existsMemberByTeamIdAndUserId(5L, 3L)).thenReturn(true);
        when(userRepo.getReferenceById(2L)).thenReturn(mgr);
        when(taskRepo.saveAndFlush(any(TaskEntity.class))).thenAnswer(inv -> {
            TaskEntity saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 101L);
            return saved;
        });
        when(taskRepo.findByIdWithDetails(101L)).thenReturn(Optional.empty());

        TaskService service = new TaskService(taskRepo, projectRepo, teamRepo, userRepo);
        TaskResponse res = service.createTask(
                new CreateTaskRequest(10L, 3L, "  New Task  ", "Details", Priority.HIGH, TaskStatus.TODO, LocalDate.of(2027, 2, 1)),
                new AuthenticatedUser(mgr)
        );

        assertThat(res.id()).isEqualTo(101L);
        assertThat(res.title()).isEqualTo("New Task");
        assertThat(res.createdById()).isEqualTo(2L);
        assertThat(res.assignedToId()).isEqualTo(3L);

        InOrder order = inOrder(userRepo, teamRepo, projectRepo, taskRepo);
        order.verify(userRepo).findByIdForUpdate(3L);
        order.verify(teamRepo).findByIdForUpdate(5L);
        order.verify(projectRepo).findByIdWithTeam(10L);
        order.verify(taskRepo).saveAndFlush(any(TaskEntity.class));
    }

    @Test
    void createTaskRejectsInactiveOrNonMemberAssigneeAndCrossManagerAndEmployee() {
        TaskJpaRepository taskRepo = mock(TaskJpaRepository.class);
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserRepository userRepo = mock(UserRepository.class);

        UserEntity mgrA = user(2L, "Mgr A", RoleName.MANAGER, true);
        UserEntity mgrB = user(3L, "Mgr B", RoleName.MANAGER, true);
        UserEntity emp = user(4L, "Emp", RoleName.EMPLOYEE, true);
        UserEntity inactive = user(5L, "Inactive", RoleName.EMPLOYEE, false);
        TeamEntity teamA = team(5L, "Team A", mgrA);
        ProjectEntity projA = project(10L, "Proj A", teamA);

        when(projectRepo.findTeamIdByProjectId(10L)).thenReturn(Optional.of(5L));
        when(projectRepo.findTeamIdByProjectId(999L)).thenReturn(Optional.empty());
        when(teamRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(teamA));
        when(projectRepo.findByIdWithTeam(10L)).thenReturn(Optional.of(projA));
        when(userRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(inactive));
        when(userRepo.findByIdForUpdate(4L)).thenReturn(Optional.of(emp));
        when(teamRepo.existsMemberByTeamIdAndUserId(5L, 4L)).thenReturn(false);

        TaskService service = new TaskService(taskRepo, projectRepo, teamRepo, userRepo);
        LocalDate due = LocalDate.of(2027, 2, 1);

        assertThatThrownBy(() -> service.createTask(new CreateTaskRequest(10L, null, "No", null, Priority.LOW, TaskStatus.TODO, due), new AuthenticatedUser(emp)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.createTask(new CreateTaskRequest(999L, null, "Missing", null, Priority.LOW, TaskStatus.TODO, due), new AuthenticatedUser(mgrA)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.createTask(new CreateTaskRequest(10L, null, "Cross", null, Priority.LOW, TaskStatus.TODO, due), new AuthenticatedUser(mgrB)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.createTask(new CreateTaskRequest(10L, 5L, "Inactive", null, Priority.LOW, TaskStatus.TODO, due), new AuthenticatedUser(mgrA)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("active");
        assertThatThrownBy(() -> service.createTask(new CreateTaskRequest(10L, 4L, "Outsider", null, Priority.LOW, TaskStatus.TODO, due), new AuthenticatedUser(mgrA)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("member");
    }

    @Test
    void updateTaskRejectsProjectMoveAndAllowsUnassigning() {
        TaskJpaRepository taskRepo = mock(TaskJpaRepository.class);
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserEntity mgr = user(2L, "Mgr", RoleName.MANAGER, true);
        UserEntity emp = user(3L, "Emp", RoleName.EMPLOYEE, true);
        TeamEntity t = team(5L, "Core", mgr);
        ProjectEntity p = project(10L, "Portal", t);
        TaskEntity tk = task(100L, p, emp, mgr);

        when(taskRepo.findTeamIdByTaskId(100L)).thenReturn(Optional.of(5L));
        when(teamRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(t));
        when(taskRepo.findByIdForUpdate(100L)).thenReturn(Optional.of(tk));
        when(taskRepo.findByIdWithDetails(100L)).thenReturn(Optional.of(tk));
        when(taskRepo.saveAndFlush(any(TaskEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        TaskService service = new TaskService(taskRepo, mock(ProjectRepository.class), teamRepo, mock(UserRepository.class));
        LocalDate due = LocalDate.of(2027, 3, 1);

        assertThatThrownBy(() -> service.updateTask(
                100L,
                new UpdateTaskRequest(99L, null, "Move", "D", Priority.HIGH, TaskStatus.IN_PROGRESS, due),
                new AuthenticatedUser(mgr)
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("cannot be changed");

        TaskResponse updated = service.updateTask(
                100L,
                new UpdateTaskRequest(null, null, "Updated", "New desc", Priority.HIGH, TaskStatus.IN_PROGRESS, due),
                new AuthenticatedUser(mgr)
        );
        assertThat(updated.title()).isEqualTo("Updated");
        assertThat(updated.assignedTo()).isNull();
        assertThat(updated.assignedToId()).isNull();
        assertThat(updated.createdById()).isEqualTo(2L);
    }

    @Test
    void employeeCanUpdateStatusOnlyOnAssignedTaskAndCannotDelete() {
        TaskJpaRepository taskRepo = mock(TaskJpaRepository.class);
        UserEntity mgr = user(2L, "Mgr", RoleName.MANAGER, true);
        UserEntity emp1 = user(3L, "Emp One", RoleName.EMPLOYEE, true);
        UserEntity emp2 = user(4L, "Emp Two", RoleName.EMPLOYEE, true);
        ProjectEntity p = project(10L, "Portal", team(5L, "Core", mgr));
        TaskEntity tk = task(100L, p, emp1, mgr);

        when(taskRepo.findByIdForUpdate(100L)).thenReturn(Optional.of(tk));
        when(taskRepo.findByIdWithDetails(100L)).thenReturn(Optional.of(tk));
        when(taskRepo.saveAndFlush(any(TaskEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        TaskService service = new TaskService(taskRepo, mock(ProjectRepository.class), mock(TeamRepository.class), mock(UserRepository.class));

        TaskResponse res = service.updateTaskStatus(100L, TaskStatus.DONE, new AuthenticatedUser(emp1));
        assertThat(res.status()).isEqualTo(TaskStatus.DONE);
        assertThat(res.title()).isEqualTo("Original");
        assertThat(res.description()).isEqualTo("Original desc");

        assertThatThrownBy(() -> service.updateTaskStatus(100L, TaskStatus.IN_PROGRESS, new AuthenticatedUser(emp2)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.deleteTask(100L, new AuthenticatedUser(emp1)))
                .isInstanceOf(AccessDeniedException.class);
    }
}
