package com.worksphere.service;

import com.worksphere.dto.CreateTeamRequest;
import com.worksphere.dto.TeamMemberResponse;
import com.worksphere.dto.TeamResponse;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ConflictException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeamServiceTest {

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

    @Test
    void adminListsAllTeamsWithAggregatedCountsAndManagerSeesOnlyOwn() {
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        UserEntity mgr1 = user(2L, "Manager One", RoleName.MANAGER, true);
        UserEntity mgr2 = user(3L, "Manager Two", RoleName.MANAGER, true);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN, true);

        TeamEntity t1 = team(10L, "Core", mgr1);
        TeamEntity t2 = team(20L, "Mobile", mgr2);

        when(teamRepo.findAllWithManagerOrderByIdAsc()).thenReturn(List.of(t1, t2));
        when(teamRepo.findAllByManagerIdWithManager(2L)).thenReturn(List.of(t1));
        when(teamRepo.countMembersByTeamIds(List.of(10L, 20L)))
                .thenReturn(List.of(new Object[]{10L, 3L}, new Object[]{20L, 1L}));
        when(teamRepo.countMembersByTeamIds(List.of(10L)))
                .thenReturn(List.<Object[]>of(new Object[]{10L, 3L}));

        TeamService service = new TeamService(teamRepo, userRepo);

        List<TeamResponse> adminView = service.listTeams(new AuthenticatedUser(admin));
        assertThat(adminView).hasSize(2);
        assertThat(adminView.get(0).memberCount()).isEqualTo(3L);
        assertThat(adminView.get(1).memberCount()).isEqualTo(1L);

        List<TeamResponse> mgrView = service.listTeams(new AuthenticatedUser(mgr1));
        assertThat(mgrView).hasSize(1);
        assertThat(mgrView.get(0).id()).isEqualTo(10L);
        assertThat(mgrView.get(0).memberCount()).isEqualTo(3L);
    }

    @Test
    void managerCannotViewOtherManagersTeamOrMembers() {
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserEntity mgr1 = user(2L, "Manager One", RoleName.MANAGER, true);
        UserEntity mgr2 = user(3L, "Manager Two", RoleName.MANAGER, true);
        TeamEntity otherTeam = team(20L, "Mobile", mgr2);

        when(teamRepo.findByIdWithManager(20L)).thenReturn(Optional.of(otherTeam));
        when(teamRepo.findByIdWithMembers(20L)).thenReturn(Optional.of(otherTeam));

        TeamService service = new TeamService(teamRepo, mock(UserRepository.class));

        assertThatThrownBy(() -> service.getTeam(20L, new AuthenticatedUser(mgr1)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.listMembers(20L, new AuthenticatedUser(mgr1)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createTeamHandlesDuplicateNameAndDataIntegrityViolationAs409() {
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN, true);
        TeamService service = new TeamService(teamRepo, mock(UserRepository.class));

        when(teamRepo.existsByNameIgnoreCase("Core")).thenReturn(true);
        assertThatThrownBy(() -> service.createTeam(new CreateTeamRequest("Core", null, null), new AuthenticatedUser(admin)))
                .isInstanceOf(ConflictException.class);

        when(teamRepo.existsByNameIgnoreCase("Race Team")).thenReturn(false);
        when(teamRepo.saveAndFlush(any(TeamEntity.class))).thenThrow(new DataIntegrityViolationException("unique"));
        assertThatThrownBy(() -> service.createTeam(new CreateTeamRequest("Race Team", null, null), new AuthenticatedUser(admin)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void createTeamValidatesManagerRoleAndActiveStatus() {
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN, true);
        UserEntity employee = user(4L, "Emp", RoleName.EMPLOYEE, true);
        UserEntity inactiveMgr = user(5L, "Inactive Mgr", RoleName.MANAGER, false);

        when(teamRepo.existsByNameIgnoreCase(any())).thenReturn(false);
        when(userRepo.findByIdForUpdate(4L)).thenReturn(Optional.of(employee));
        when(userRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(inactiveMgr));

        TeamService service = new TeamService(teamRepo, userRepo);

        assertThatThrownBy(() -> service.createTeam(new CreateTeamRequest("T1", null, 4L), new AuthenticatedUser(admin)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("MANAGER role");
        assertThatThrownBy(() -> service.createTeam(new CreateTeamRequest("T2", null, 5L), new AuthenticatedUser(admin)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("active");
    }

    @Test
    void addMemberLocksUserBeforeTeamRejectsInactiveAndUsesIdMatching() {
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN, true);
        UserEntity emp = user(4L, "Emp", RoleName.EMPLOYEE, true);
        UserEntity empSeparateInstance = user(4L, "Emp", RoleName.EMPLOYEE, true);
        UserEntity inactive = user(5L, "Inactive", RoleName.EMPLOYEE, false);

        TeamEntity t = team(10L, "Core", null);

        when(userRepo.findByIdForUpdate(4L)).thenReturn(Optional.of(emp));
        when(userRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(inactive));
        when(teamRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(t));
        when(teamRepo.saveAndFlush(any(TeamEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        TeamService service = new TeamService(teamRepo, userRepo);

        TeamMemberResponse added = service.addMember(10L, 4L, new AuthenticatedUser(admin));
        assertThat(added.id()).isEqualTo(4L);

        // Verify global lock order: user locked BEFORE team
        InOrder order = inOrder(userRepo, teamRepo);
        order.verify(userRepo).findByIdForUpdate(4L);
        order.verify(teamRepo).findByIdForUpdate(10L);

        // Replace with a distinct instance sharing the same ID to verify ID-based duplicate detection
        t.getMembers().clear();
        t.getMembers().add(empSeparateInstance);
        assertThatThrownBy(() -> service.addMember(10L, 4L, new AuthenticatedUser(admin)))
                .isInstanceOf(ConflictException.class);

        assertThatThrownBy(() -> service.addMember(10L, 5L, new AuthenticatedUser(admin)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("active");
    }

    @Test
    void removeMemberUsesIdMatchingAndThrows404WhenAbsent() {
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN, true);
        UserEntity emp = user(4L, "Emp", RoleName.EMPLOYEE, true);
        TeamEntity t = team(10L, "Core", null);
        t.getMembers().add(emp);

        when(teamRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(t));
        when(teamRepo.saveAndFlush(any(TeamEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        TeamService service = new TeamService(teamRepo, mock(UserRepository.class));

        service.removeMember(10L, 4L, new AuthenticatedUser(admin));
        assertThat(t.getMembers()).isEmpty();
        verify(teamRepo).saveAndFlush(t);

        assertThatThrownBy(() -> service.removeMember(10L, 4L, new AuthenticatedUser(admin)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateTeamManagerAssignsChangesAndUnassignsWithLockOrderAndRoleValidation() {
        TeamRepository teamRepo = mock(TeamRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        UserEntity admin = user(1L, "Admin", RoleName.ADMIN, true);
        UserEntity mgr1 = user(2L, "Manager One", RoleName.MANAGER, true);
        UserEntity emp = user(4L, "Emp", RoleName.EMPLOYEE, true);
        UserEntity inactiveMgr = user(5L, "Inactive Mgr", RoleName.MANAGER, false);
        TeamEntity t = team(10L, "Development Team", null);

        when(userRepo.findByIdForUpdate(2L)).thenReturn(Optional.of(mgr1));
        when(userRepo.findByIdForUpdate(4L)).thenReturn(Optional.of(emp));
        when(userRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(inactiveMgr));
        when(userRepo.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        when(teamRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(t));
        when(teamRepo.findByIdForUpdate(404L)).thenReturn(Optional.empty());
        when(teamRepo.saveAndFlush(any(TeamEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(teamRepo.countMembersByTeamIds(List.of(10L)))
                .thenReturn(List.<Object[]>of(new Object[]{10L, 2L}));

        TeamService service = new TeamService(teamRepo, userRepo);

        // Assign active MANAGER -> locks user before team and preserves memberCount
        TeamResponse assigned = service.updateTeamManager(10L, 2L, new AuthenticatedUser(admin));
        assertThat(assigned.managerId()).isEqualTo(2L);
        assertThat(assigned.managerName()).isEqualTo("Manager One");
        assertThat(assigned.memberCount()).isEqualTo(2L);

        InOrder order = inOrder(userRepo, teamRepo);
        order.verify(userRepo).findByIdForUpdate(2L);
        order.verify(teamRepo).findByIdForUpdate(10L);

        // Unassign manager (null)
        TeamResponse unassigned = service.updateTeamManager(10L, null, new AuthenticatedUser(admin));
        assertThat(unassigned.managerId()).isNull();
        assertThat(unassigned.managerName()).isNull();
        assertThat(unassigned.memberCount()).isEqualTo(2L);

        // Validation failures
        assertThatThrownBy(() -> service.updateTeamManager(10L, 4L, new AuthenticatedUser(admin)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("MANAGER role");
        assertThatThrownBy(() -> service.updateTeamManager(10L, 5L, new AuthenticatedUser(admin)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("active");
        assertThatThrownBy(() -> service.updateTeamManager(10L, 99L, new AuthenticatedUser(admin)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.updateTeamManager(404L, 2L, new AuthenticatedUser(admin)))
                .isInstanceOf(ResourceNotFoundException.class);

        // Non-ADMIN denied
        assertThatThrownBy(() -> service.updateTeamManager(10L, 2L, new AuthenticatedUser(mgr1)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.updateTeamManager(10L, 2L, new AuthenticatedUser(emp)))
                .isInstanceOf(AccessDeniedException.class);
    }
}
