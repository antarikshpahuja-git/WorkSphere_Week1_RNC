package com.worksphere.service;

import com.worksphere.dto.AdminUserResponse;
import com.worksphere.dto.CreateUserRequest;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ConflictException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class AdminUserServiceTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private static UserEntity buildUser(Long id, String email, RoleName role, boolean active, int tokenVersion) {
        UserEntity user = new UserEntity();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFullName("User " + id);
        user.setEmail(email);
        user.setPasswordHash("$2a$04$existing");
        user.setRole(new RoleEntity(role, role.name()));
        user.setActive(active);
        user.setTokenVersion(tokenVersion);
        return user;
    }

    @Test
    void createUserHashesPasswordNormalizesEmailAndDoesNotLogSecret(CapturedOutput output) {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        RefreshTokenRepository refreshRepo = mock(RefreshTokenRepository.class);

        when(userRepo.existsByEmailIgnoreCase("new.member@worksphere.local")).thenReturn(false);
        when(roleRepo.findByName(RoleName.EMPLOYEE)).thenReturn(Optional.of(new RoleEntity(RoleName.EMPLOYEE, "Employee")));
        when(userRepo.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 10L);
            return u;
        });

        AdminUserService service = new AdminUserService(userRepo, roleRepo, refreshRepo, encoder);
        String rawPass = "VeryStr0ng!NewUserPass";

        AdminUserResponse res = service.createUser(
                new CreateUserRequest("New Member", "  New.Member@WorkSphere.Local ", rawPass, RoleName.EMPLOYEE, "Engineer"),
                1L
        );

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(captor.capture());
        UserEntity saved = captor.getValue();

        assertThat(res.id()).isEqualTo(10L);
        assertThat(res.email()).isEqualTo("new.member@worksphere.local");
        assertThat(res.role()).isEqualTo(RoleName.EMPLOYEE);
        assertThat(res.active()).isTrue();
        assertThat(saved.getTokenVersion()).isZero();
        assertThat(encoder.matches(rawPass, saved.getPasswordHash())).isTrue();
        assertThat(output.getAll()).doesNotContain(rawPass).doesNotContain(saved.getPasswordHash());
    }

    @Test
    void createUserRejectsDuplicateEmail() {
        UserRepository userRepo = mock(UserRepository.class);
        AdminUserService service = new AdminUserService(userRepo, mock(RoleRepository.class), mock(RefreshTokenRepository.class), encoder);
        when(userRepo.existsByEmailIgnoreCase("dup@worksphere.local")).thenReturn(true);

        assertThatThrownBy(() -> service.createUser(
                new CreateUserRequest("Dup", "dup@worksphere.local", "VeryStr0ng!Password", RoleName.EMPLOYEE, null),
                1L
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void getUserThrowsNotFoundWhenMissing() {
        UserRepository userRepo = mock(UserRepository.class);
        when(userRepo.findById(999L)).thenReturn(Optional.empty());
        AdminUserService service = new AdminUserService(userRepo, mock(RoleRepository.class), mock(RefreshTokenRepository.class), encoder);

        assertThatThrownBy(() -> service.getUser(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateRoleChangesRoleIncrementsTokenVersionAndRevokesRefreshTokens() {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        RefreshTokenRepository refreshRepo = mock(RefreshTokenRepository.class);

        UserEntity admin1 = buildUser(1L, "admin1@worksphere.local", RoleName.ADMIN, true, 0);
        UserEntity target = buildUser(2L, "emp@worksphere.local", RoleName.EMPLOYEE, true, 3);

        when(userRepo.findActiveByRoleForUpdate(RoleName.ADMIN)).thenReturn(List.of(admin1));
        when(userRepo.findByIdForUpdate(2L)).thenReturn(Optional.of(target));
        when(roleRepo.findByName(RoleName.MANAGER)).thenReturn(Optional.of(new RoleEntity(RoleName.MANAGER, "Manager")));
        when(userRepo.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminUserService service = new AdminUserService(userRepo, roleRepo, refreshRepo, encoder);
        AdminUserResponse res = service.updateRole(2L, RoleName.MANAGER, 1L);

        assertThat(res.role()).isEqualTo(RoleName.MANAGER);
        assertThat(target.getTokenVersion()).isEqualTo(4);
        verify(refreshRepo).revokeAllForUser(eq(2L), any(Instant.class));
    }

    @Test
    void updateRoleNoOpDoesNotBumpTokenVersion() {
        UserRepository userRepo = mock(UserRepository.class);
        RefreshTokenRepository refreshRepo = mock(RefreshTokenRepository.class);
        UserEntity target = buildUser(2L, "emp@worksphere.local", RoleName.EMPLOYEE, true, 3);

        when(userRepo.findActiveByRoleForUpdate(RoleName.ADMIN)).thenReturn(List.of());
        when(userRepo.findByIdForUpdate(2L)).thenReturn(Optional.of(target));

        AdminUserService service = new AdminUserService(userRepo, mock(RoleRepository.class), refreshRepo, encoder);
        AdminUserResponse res = service.updateRole(2L, RoleName.EMPLOYEE, 1L);

        assertThat(res.role()).isEqualTo(RoleName.EMPLOYEE);
        assertThat(target.getTokenVersion()).isEqualTo(3);
        verify(refreshRepo, never()).revokeAllForUser(any(), any());
    }

    @Test
    void preventsDemotingLastActiveAdmin() {
        UserRepository userRepo = mock(UserRepository.class);
        UserEntity onlyAdmin = buildUser(1L, "only@worksphere.local", RoleName.ADMIN, true, 0);

        when(userRepo.findActiveByRoleForUpdate(RoleName.ADMIN)).thenReturn(List.of(onlyAdmin));
        when(userRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(onlyAdmin));

        AdminUserService service = new AdminUserService(userRepo, mock(RoleRepository.class), mock(RefreshTokenRepository.class), encoder);

        assertThatThrownBy(() -> service.updateRole(1L, RoleName.MANAGER, 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("last active ADMIN");
        verify(userRepo, never()).save(any());
    }

    @Test
    void preventsSelfDeactivation() {
        UserRepository userRepo = mock(UserRepository.class);
        AdminUserService service = new AdminUserService(userRepo, mock(RoleRepository.class), mock(RefreshTokenRepository.class), encoder);

        assertThatThrownBy(() -> service.updateStatus(1L, false, 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("own account");
    }

    @Test
    void preventsDeactivatingLastActiveAdmin() {
        UserRepository userRepo = mock(UserRepository.class);
        UserEntity onlyAdmin = buildUser(2L, "only@worksphere.local", RoleName.ADMIN, true, 0);

        when(userRepo.findActiveByRoleForUpdate(RoleName.ADMIN)).thenReturn(List.of(onlyAdmin));
        when(userRepo.findByIdForUpdate(2L)).thenReturn(Optional.of(onlyAdmin));

        AdminUserService service = new AdminUserService(userRepo, mock(RoleRepository.class), mock(RefreshTokenRepository.class), encoder);

        assertThatThrownBy(() -> service.updateStatus(2L, false, 99L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("last active ADMIN");
        verify(userRepo, never()).save(any());
    }

    @Test
    void deactivationIncrementsTokenVersionAndRevokesRefreshTokens() {
        UserRepository userRepo = mock(UserRepository.class);
        RefreshTokenRepository refreshRepo = mock(RefreshTokenRepository.class);
        UserEntity admin1 = buildUser(1L, "admin1@worksphere.local", RoleName.ADMIN, true, 0);
        UserEntity target = buildUser(5L, "target@worksphere.local", RoleName.MANAGER, true, 2);

        when(userRepo.findActiveByRoleForUpdate(RoleName.ADMIN)).thenReturn(List.of(admin1));
        when(userRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(target));
        when(userRepo.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminUserService service = new AdminUserService(userRepo, mock(RoleRepository.class), refreshRepo, encoder);
        AdminUserResponse res = service.updateStatus(5L, false, 1L);

        assertThat(res.active()).isFalse();
        assertThat(target.getTokenVersion()).isEqualTo(3);
        verify(refreshRepo).revokeAllForUser(eq(5L), any(Instant.class));
    }
}
