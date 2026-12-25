package com.worksphere.config;

import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class AdminBootstrapRunnerTest {

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);

    @Test
    void provisionsInitialAdminWithBcryptAndDoesNotLogPassword(CapturedOutput output) {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        when(userRepo.countByRole_Name(RoleName.ADMIN)).thenReturn(0L);
        when(userRepo.existsByEmailIgnoreCase("admin@worksphere.local")).thenReturn(false);
        when(roleRepo.findByName(RoleName.ADMIN)).thenReturn(Optional.of(new RoleEntity(RoleName.ADMIN, "Admin")));

        String secretPass = "SuperStr0ng!BootstrapPass";
        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepo, roleRepo, passwordEncoder,
                "Admin@WorkSphere.Local", secretPass, "Root Admin"
        );

        runner.run(null);

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(captor.capture());
        UserEntity saved = captor.getValue();

        assertThat(saved.getEmail()).isEqualTo("admin@worksphere.local");
        assertThat(saved.getRole().getName()).isEqualTo(RoleName.ADMIN);
        assertThat(saved.getPasswordHash()).isNotEqualTo(secretPass);
        assertThat(passwordEncoder.matches(secretPass, saved.getPasswordHash())).isTrue();
        assertThat(output.getAll()).doesNotContain(secretPass);
        assertThat(output.getAll()).doesNotContain(saved.getPasswordHash());
    }

    @Test
    void skipsWithoutOverwritingWhenAdminAlreadyExists() {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        when(userRepo.countByRole_Name(RoleName.ADMIN)).thenReturn(1L);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepo, roleRepo, passwordEncoder,
                "admin@worksphere.local", "AnotherStr0ng!Password", "Root Admin"
        );

        runner.run(null);

        verify(userRepo, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void failsSafelyOnPartialConfiguration() {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        when(userRepo.countByRole_Name(RoleName.ADMIN)).thenReturn(0L);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepo, roleRepo, passwordEncoder,
                "admin@worksphere.local", "", "Root Admin"
        );

        assertThatThrownBy(() -> runner.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Incomplete bootstrap configuration");
    }

    @Test
    void failsSafelyOnWeakPassword() {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        when(userRepo.countByRole_Name(RoleName.ADMIN)).thenReturn(0L);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepo, roleRepo, passwordEncoder,
                "admin@worksphere.local", "short", "Root Admin"
        );

        assertThatThrownBy(() -> runner.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("12 characters");
    }

    @Test
    void warnsAndSkipsWhenNoEnvVarsSet(CapturedOutput output) {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        when(userRepo.countByRole_Name(RoleName.ADMIN)).thenReturn(0L);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepo, roleRepo, passwordEncoder,
                "", "", ""
        );

        runner.run(null);

        verify(userRepo, never()).save(org.mockito.ArgumentMatchers.any());
        assertThat(output.getAll()).contains("No ADMIN account exists");
    }
}
