package com.worksphere.service;

import com.worksphere.dto.CreateTaskRequest;
import com.worksphere.dto.TaskResponse;
import com.worksphere.dto.UpdateTaskRequest;
import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TaskEntity;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.model.TaskStatus;
import com.worksphere.repository.ProjectRepository;
import com.worksphere.repository.TaskJpaRepository;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Profile("!test")
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskJpaRepository taskJpaRepository;
    private final ProjectRepository projectRepository;
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;

    public TaskService(
            TaskJpaRepository taskJpaRepository,
            ProjectRepository projectRepository,
            TeamRepository teamRepository,
            UserRepository userRepository
    ) {
        this.taskJpaRepository = taskJpaRepository;
        this.projectRepository = projectRepository;
        this.teamRepository = teamRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> listTasks(AuthenticatedUser currentUser) {
        List<TaskEntity> tasks = switch (currentUser.getRole()) {
            case ADMIN -> taskJpaRepository.findAllWithDetailsOrderByIdAsc();
            case MANAGER -> taskJpaRepository.findAllByManagerIdWithDetails(currentUser.getId());
            case EMPLOYEE -> taskJpaRepository.findAllByAssignedToIdWithDetails(currentUser.getId());
        };
        return tasks.stream()
                .map(TaskResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(Long taskId, AuthenticatedUser currentUser) {
        TaskEntity task = taskJpaRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        assertCanViewOrUpdateStatus(task, currentUser);
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse createTask(CreateTaskRequest request, AuthenticatedUser currentUser) {
        if (currentUser.getRole() != RoleName.ADMIN && currentUser.getRole() != RoleName.MANAGER) {
            throw new AccessDeniedException("You do not have permission to create tasks.");
        }

        // Scalar lookup first so we can acquire locks in strict global order: users -> teams -> projects
        Long teamId = projectRepository.findTeamIdByProjectId(request.projectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));

        UserEntity assignee = lockAndValidateActiveUser(request.assignedToId());

        TeamEntity team = teamRepository.findByIdForUpdate(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        if (currentUser.getRole() == RoleName.MANAGER) {
            assertManagerOwnsTeam(team, currentUser.getId());
        }

        ProjectEntity project = projectRepository.findByIdWithTeam(request.projectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));

        if (!team.getId().equals(project.getTeam().getId())) {
            throw new BadRequestException("Project team changed concurrently; please retry.");
        }

        if (assignee != null && !teamRepository.existsMemberByTeamIdAndUserId(team.getId(), assignee.getId())) {
            throw new BadRequestException("Assignee must be an active member of the project's team.");
        }

        UserEntity creator = userRepository.getReferenceById(currentUser.getId());

        TaskEntity task = new TaskEntity();
        task.setTitle(request.title().trim());
        task.setDescription(request.description() == null ? "" : request.description().trim());
        task.setProject(project);
        task.setAssignedTo(assignee);
        task.setCreatedBy(creator);
        task.setPriority(request.priority());
        task.setStatus(request.status());
        task.setDueDate(request.dueDate());

        TaskEntity saved = taskJpaRepository.saveAndFlush(task);
        log.info("User userId={} (role={}) created taskId={} in projectId={}",
                currentUser.getId(), currentUser.getRole(), saved.getId(), project.getId());

        TaskEntity hydrated = taskJpaRepository.findByIdWithDetails(saved.getId()).orElse(saved);
        return TaskResponse.from(hydrated);
    }

    @Transactional
    public TaskResponse updateTask(Long taskId, UpdateTaskRequest request, AuthenticatedUser currentUser) {
        if (currentUser.getRole() != RoleName.ADMIN && currentUser.getRole() != RoleName.MANAGER) {
            throw new AccessDeniedException("You do not have permission to update tasks.");
        }

        // Scalar lookup first so we acquire locks in strict global order: users -> teams -> tasks
        Long teamId = taskJpaRepository.findTeamIdByTaskId(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        UserEntity newAssignee = lockAndValidateActiveUser(request.assignedToId());

        TeamEntity team = teamRepository.findByIdForUpdate(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found."));

        if (currentUser.getRole() == RoleName.MANAGER) {
            assertManagerOwnsTeam(team, currentUser.getId());
        }

        // Lock task row without nullable outer joins for PostgreSQL FOR UPDATE safety
        TaskEntity lockedTask = taskJpaRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        // Load relations via separate JOIN FETCH query
        TaskEntity task = taskJpaRepository.findByIdWithDetails(lockedTask.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        if (!team.getId().equals(task.getProject().getTeam().getId())) {
            throw new BadRequestException("Task team changed concurrently; please retry.");
        }

        if (request.projectId() != null && !request.projectId().equals(task.getProject().getId())) {
            throw new BadRequestException("Task project cannot be changed after creation.");
        }

        if (newAssignee != null && !teamRepository.existsMemberByTeamIdAndUserId(team.getId(), newAssignee.getId())) {
            throw new BadRequestException("Assignee must be an active member of the project's team.");
        }

        task.setTitle(request.title().trim());
        task.setDescription(request.description() == null ? "" : request.description().trim());
        task.setAssignedTo(newAssignee); // null explicitly unassigns the task
        task.setPriority(request.priority());
        task.setStatus(request.status());
        task.setDueDate(request.dueDate());

        taskJpaRepository.saveAndFlush(task);
        log.info("User userId={} (role={}) updated taskId={}", currentUser.getId(), currentUser.getRole(), task.getId());

        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse updateTaskStatus(Long taskId, TaskStatus newStatus, AuthenticatedUser currentUser) {
        // Pure row lock first (no nullable outer joins)
        taskJpaRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        TaskEntity task = taskJpaRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        assertCanViewOrUpdateStatus(task, currentUser);

        task.setStatus(newStatus);
        taskJpaRepository.saveAndFlush(task);
        log.info("User userId={} (role={}) updated status of taskId={} to {}",
                currentUser.getId(), currentUser.getRole(), task.getId(), newStatus);

        return TaskResponse.from(task);
    }

    @Transactional
    public void deleteTask(Long taskId, AuthenticatedUser currentUser) {
        if (currentUser.getRole() != RoleName.ADMIN && currentUser.getRole() != RoleName.MANAGER) {
            throw new AccessDeniedException("You do not have permission to delete tasks.");
        }

        // Pure row lock first (no nullable outer joins)
        taskJpaRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        TaskEntity task = taskJpaRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        if (currentUser.getRole() == RoleName.MANAGER) {
            assertManagerOwnsTeam(task.getProject().getTeam(), currentUser.getId());
        }

        taskJpaRepository.delete(task);
        taskJpaRepository.flush();
        log.info("User userId={} (role={}) deleted taskId={}", currentUser.getId(), currentUser.getRole(), taskId);
    }

    private UserEntity lockAndValidateActiveUser(Long assignedToId) {
        if (assignedToId == null) {
            return null;
        }
        UserEntity user = userRepository.findByIdForUpdate(assignedToId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignee user not found."));
        if (!user.isActive()) {
            throw new BadRequestException("Assignee account must be active.");
        }
        return user;
    }

    private void assertCanViewOrUpdateStatus(TaskEntity task, AuthenticatedUser currentUser) {
        switch (currentUser.getRole()) {
            case ADMIN -> {
                // Full access
            }
            case MANAGER -> assertManagerOwnsTeam(task.getProject().getTeam(), currentUser.getId());
            case EMPLOYEE -> {
                UserEntity assignee = task.getAssignedTo();
                if (assignee == null || !currentUser.getId().equals(assignee.getId())) {
                    throw new AccessDeniedException("You do not have permission to access this task.");
                }
            }
        }
    }

    private static void assertManagerOwnsTeam(TeamEntity team, Long managerUserId) {
        UserEntity manager = team.getManager();
        if (manager == null || !managerUserId.equals(manager.getId())) {
            throw new AccessDeniedException("You do not have permission to manage tasks for this team.");
        }
    }
}
