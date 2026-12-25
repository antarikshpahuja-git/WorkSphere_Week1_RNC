package com.worksphere;

import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.ProjectStatus;
import com.worksphere.entity.RefreshTokenEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TaskEntity;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;
import com.worksphere.repository.ProjectRepository;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.TaskJpaRepository;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies real PostgreSQL connectivity, Flyway V1 migration, canonical roles,
 * relational mappings, and constraints. Rolls back every test transaction.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class PostgresPersistenceTest {

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TaskJpaRepository taskJpaRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void flywaySeedsCanonicalRoles() {
        List<RoleName> names = roleRepository.findAll().stream()
                .map(RoleEntity::getName)
                .toList();
        assertThat(names).containsExactlyInAnyOrder(
                RoleName.ADMIN, RoleName.MANAGER, RoleName.EMPLOYEE
        );
    }

    @Test
    void fullRelationalGraphPersistsAndQueriesCleanly() {
        RoleEntity managerRole = roleRepository.findByName(RoleName.MANAGER).orElseThrow();
        RoleEntity employeeRole = roleRepository.findByName(RoleName.EMPLOYEE).orElseThrow();

        UserEntity manager = new UserEntity();
        manager.setFullName("Stage2 Manager");
        manager.setEmail("stage2.manager." + UUID.randomUUID() + "@worksphere.local");
        manager.setPasswordHash("non-plaintext-placeholder-hash");
        manager.setRole(managerRole);
        manager = userRepository.saveAndFlush(manager);

        UserEntity employee = new UserEntity();
        employee.setFullName("Stage2 Employee");
        employee.setEmail("stage2.employee." + UUID.randomUUID() + "@worksphere.local");
        employee.setPasswordHash("non-plaintext-placeholder-hash");
        employee.setRole(employeeRole);
        employee = userRepository.saveAndFlush(employee);

        TeamEntity team = new TeamEntity();
        team.setName("Stage2 Team " + UUID.randomUUID());
        team.setManager(manager);
        team.getMembers().add(employee);
        team = teamRepository.saveAndFlush(team);

        ProjectEntity project = new ProjectEntity();
        project.setName("Stage2 Project");
        project.setTeam(team);
        project.setStatus(ProjectStatus.ACTIVE);
        project.setProgress(40);
        project = projectRepository.saveAndFlush(project);

        TaskEntity task = new TaskEntity();
        task.setTitle("Verify PostgreSQL persistence");
        task.setDescription("Created inside rolled-back integration test");
        task.setProject(project);
        task.setAssignedTo(employee);
        task.setCreatedBy(manager);
        task.setPriority(Priority.HIGH);
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setDueDate(LocalDate.of(2027, 2, 1));
        task = taskJpaRepository.saveAndFlush(task);

        RefreshTokenEntity refreshToken = new RefreshTokenEntity();
        refreshToken.setUser(employee);
        refreshToken.setFamilyId(UUID.randomUUID());
        refreshToken.setTokenHash("a".repeat(64));
        refreshToken.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        refreshToken = refreshTokenRepository.saveAndFlush(refreshToken);

        assertThat(teamRepository.existsByIdAndManager_Id(team.getId(), manager.getId())).isTrue();
        assertThat(projectRepository.findAllByTeam_Manager_Id(manager.getId())).extracting(ProjectEntity::getId).contains(project.getId());
        assertThat(taskJpaRepository.findAllByAssignedTo_Id(employee.getId())).extracting(TaskEntity::getId).contains(task.getId());
        assertThat(refreshTokenRepository.findByTokenHash(refreshToken.getTokenHash())).isPresent();
    }

    @Test
    void duplicateEmailConstraintIsEnforcedByPostgres() {
        RoleEntity employeeRole = roleRepository.findByName(RoleName.EMPLOYEE).orElseThrow();
        String email = "dup." + UUID.randomUUID() + "@worksphere.local";

        UserEntity first = new UserEntity();
        first.setFullName("First");
        first.setEmail(email);
        first.setPasswordHash("non-plaintext-placeholder-hash");
        first.setRole(employeeRole);
        userRepository.saveAndFlush(first);

        UserEntity second = new UserEntity();
        second.setFullName("Second");
        second.setEmail(email);
        second.setPasswordHash("non-plaintext-placeholder-hash");
        second.setRole(employeeRole);

        assertThatThrownBy(() -> userRepository.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
