package com.worksphere;

import com.worksphere.entity.PasswordResetTokenEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.PasswordResetTokenRepository;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.TokenHashUtil;
import com.worksphere.service.PasswordResetService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end PostgreSQL integration tests for Forgot Password & Reset Password.
 * Uses isolated synthetic accounts and cleans up strictly its own created user.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.security.rate-limit.login.max-requests=1000",
        "app.security.rate-limit.refresh.max-requests=1000",
        "app.security.rate-limit.forgot-password.max-requests=1000",
        "app.security.rate-limit.reset-password.max-requests=1000"
})
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class PasswordResetIntegrationTest {

    private static final String INITIAL_PASSWORD = "InitialResetIT!Password1";
    private static final String UPDATED_PASSWORD = "UpdatedResetIT!Password2";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserEntity testUser;

    @BeforeEach
    void setUp() {
        RoleEntity employeeRole = roleRepository.findByName(RoleName.EMPLOYEE).orElseThrow();
        UserEntity user = new UserEntity();
        user.setFullName("Reset IT User");
        user.setEmail("reset.it." + UUID.randomUUID() + "@worksphere.local");
        user.setPasswordHash(passwordEncoder.encode(INITIAL_PASSWORD));
        user.setRole(employeeRole);
        user.setActive(true);
        user.setTokenVersion(0);
        testUser = userRepository.save(user);
    }

    @AfterEach
    void tearDown() {
        if (testUser != null && testUser.getId() != null) {
            // ON DELETE CASCADE cleans up password_reset_tokens and refresh_tokens for this synthetic user
            userRepository.deleteById(testUser.getId());
        }
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        return res.getResponse().getCookie("XSRF-TOKEN");
    }

    @Test
    void forgotPasswordReturnsIdenticalGenericResponseForExistingAndMissingEmail() throws Exception {
        String existingBody = """
                {"email":"%s"}
                """.formatted(testUser.getEmail());
        String missingBody = """
                {"email":"missing.%s@worksphere.local"}
                """.formatted(UUID.randomUUID());

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(existingBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(PasswordResetService.GENERIC_FORGOT_MESSAGE));

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(PasswordResetService.GENERIC_FORGOT_MESSAGE));
    }

    @Test
    void validResetUpdatesPasswordRevokesOldSessionsAndPreventsTokenReuse() throws Exception {
        // Sign in first to create an active refresh session
        MvcResult loginBefore = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(testUser.getEmail(), INITIAL_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        Cookie oldRefreshCookie = loginBefore.getResponse().getCookie("worksphere_refresh");
        assertThat(oldRefreshCookie).isNotNull();

        // Insert a hashed synthetic reset token directly so no SMTP delivery is needed
        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity resetEntity = new PasswordResetTokenEntity();
        resetEntity.setUser(testUser);
        resetEntity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        resetEntity.setExpiresAt(Instant.now().plusSeconds(900));
        passwordResetTokenRepository.save(resetEntity);

        // Reset password succeeds
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(rawToken, UPDATED_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        // Reusing the same token fails
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(rawToken, UPDATED_PASSWORD + "X")))
                .andExpect(status().isBadRequest());

        // Old refresh session is revoked
        Cookie csrf = fetchCsrfCookie();
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(oldRefreshCookie, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isUnauthorized());

        // Old password no longer works
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(testUser.getEmail(), INITIAL_PASSWORD)))
                .andExpect(status().isUnauthorized());

        // New password works
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(testUser.getEmail(), UPDATED_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void expiredAndInvalidTokensAreRejected() throws Exception {
        String expiredRaw = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity expired = new PasswordResetTokenEntity();
        expired.setUser(testUser);
        expired.setTokenHash(TokenHashUtil.sha256Hex(expiredRaw));
        expired.setExpiresAt(Instant.now().minusSeconds(60));
        passwordResetTokenRepository.save(expired);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(expiredRaw, UPDATED_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link has expired. Please request a new one."));

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"completely-invalid-token","newPassword":"%s"}
                                """.formatted(UPDATED_PASSWORD)))
                .andExpect(status().isBadRequest());
    }
}
