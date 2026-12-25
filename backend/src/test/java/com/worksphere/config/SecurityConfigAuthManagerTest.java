package com.worksphere.config;

import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.security.AuthenticatedUser;
import com.worksphere.security.CustomUserDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Proxy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression test ensuring SecurityConfig wires a concrete ProviderManager backed by
 * DaoAuthenticationProvider instead of a self-delegating AuthenticationConfiguration proxy.
 */
class SecurityConfigAuthManagerTest {

    @Test
    void authenticationManagerDelegatesToDaoProviderWithoutRecursion() {
        SecurityConfig config = new SecurityConfig();
        PasswordEncoder encoder = new BCryptPasswordEncoder(4);
        String rawPassword = "RegressionTest!Password1";

        UserEntity user = new UserEntity();
        ReflectionTestUtils.setField(user, "id", 7L);
        user.setFullName("Regression User");
        user.setEmail("reg@worksphere.local");
        user.setPasswordHash(encoder.encode(rawPassword));
        user.setRole(new RoleEntity(RoleName.EMPLOYEE, "Employee"));
        user.setActive(true);
        user.setTokenVersion(0);

        CustomUserDetailsService userDetailsService = mock(CustomUserDetailsService.class);
        when(userDetailsService.loadUserByUsername("reg@worksphere.local"))
                .thenReturn(new AuthenticatedUser(user));
        when(userDetailsService.loadUserByUsername("missing@worksphere.local"))
                .thenThrow(new UsernameNotFoundException("Invalid credentials"));

        DaoAuthenticationProvider provider = config.daoAuthenticationProvider(userDetailsService, encoder);
        AuthenticationManager authManager = config.authenticationManager(provider);

        assertThat(Proxy.isProxyClass(authManager.getClass())).isFalse();
        assertThat(authManager).isInstanceOf(ProviderManager.class);

        Authentication result = authManager.authenticate(
                new UsernamePasswordAuthenticationToken("reg@worksphere.local", rawPassword)
        );
        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getPrincipal()).isInstanceOf(AuthenticatedUser.class);
        assertThat(((AuthenticatedUser) result.getPrincipal()).getId()).isEqualTo(7L);

        assertThatThrownBy(() -> authManager.authenticate(
                new UsernamePasswordAuthenticationToken("reg@worksphere.local", "WrongPassword!")
        )).isInstanceOf(BadCredentialsException.class);

        assertThatThrownBy(() -> authManager.authenticate(
                new UsernamePasswordAuthenticationToken("missing@worksphere.local", rawPassword)
        )).isInstanceOf(BadCredentialsException.class);

        verify(userDetailsService, times(2)).loadUserByUsername("reg@worksphere.local");
        verify(userDetailsService, times(1)).loadUserByUsername("missing@worksphere.local");
    }
}
