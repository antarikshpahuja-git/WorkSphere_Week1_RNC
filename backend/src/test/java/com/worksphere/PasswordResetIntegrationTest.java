package com.worksphere;

import com.worksphere.entity.PasswordResetTokenEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.PasswordResetTokenRepository;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end PostgreSQL integration tests for Forgot Password, token validation,
 * single-use enforcement, rejected-token commit persistence, and concurrent resets.
 * Uses isolated synthetic accounts and commits setup rows so concurrent threads observe them.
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
    private static final String SECOND_ATTEMPT_PASSWORD = "SecondAttemptIT!Password3";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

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

    private String insertResetToken(Instant expiresAt) {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity entity = new PasswordResetTokenEntity();
        entity.setUser(testUser);
        entity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        entity.setExpiresAt(expiresAt);
        passwordResetTokenRepository.save(entity);
        return rawToken;
    }

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().build();
    private static final Set<String> FORBIDDEN_PII_FIELDS = Set.of(
            "email", "fullname", "full_name", "name", "userid", "user_id", "id",
            "token", "tokenhash", "token_hash", "password", "passwordhash", "password_hash", "role"
    );
    private static final Set<String> ALLOWED_SUCCESS_KEYS = Set.of("valid");
    private static final Set<String> ALLOWED_ERROR_KEYS = Set.of(
            "timestamp", "status", "error", "message", "path", "fieldErrors"
    );

    private void assertNoPiiLeak(String responseBody, String rawToken, boolean expectSuccessSchema) {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        assertThat(root.isObject()).as("Response must be a JSON object").isTrue();

        Set<String> allowedTopLevel = expectSuccessSchema ? ALLOWED_SUCCESS_KEYS : ALLOWED_ERROR_KEYS;
        List<String> topLevelNames = new ArrayList<>(root.propertyNames());
        assertThat(topLevelNames).allMatch(allowedTopLevel::contains);

        String userEmailLower = testUser.getEmail().toLowerCase(Locale.ROOT);
        String userNameLower = testUser.getFullName().toLowerCase(Locale.ROOT);
        String userIdStr = String.valueOf(testUser.getId());

        assertNodeContainsNoPii(root, "", userEmailLower, userNameLower, userIdStr, rawToken);
    }

    private void assertNodeContainsNoPii(
            JsonNode node,
            String fieldName,
            String userEmailLower,
            String userNameLower,
            String userIdStr,
            String rawToken
    ) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                String key = entry.getKey();
                assertThat(FORBIDDEN_PII_FIELDS)
                        .as("Response must not expose sensitive field '%s'", key)
                        .doesNotContain(key.toLowerCase(Locale.ROOT));
                assertNodeContainsNoPii(entry.getValue(), key, userEmailLower, userNameLower, userIdStr, rawToken);
            }
            return;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                assertNodeContainsNoPii(item, fieldName, userEmailLower, userNameLower, userIdStr, rawToken);
            }
            return;
        }

        // Skip ISO-8601 timestamp (nanoseconds can incidentally match short numeric user IDs)
        // and numeric HTTP status code (e.g. 400 could incidentally match user ID 400).
        if ("timestamp".equals(fieldName) || ("status".equals(fieldName) && node.isIntegralNumber())) {
            return;
        }

        String text = node.isString() ? node.asString() : node.toString();
        String lower = text.toLowerCase(Locale.ROOT);
        assertThat(lower)
                .as("Field '%s' must not expose user email", fieldName)
                .doesNotContain(userEmailLower);
        assertThat(lower)
                .as("Field '%s' must not expose user full name", fieldName)
                .doesNotContain(userNameLower);
        assertThat(text)
                .as("Field '%s' must not expose user ID", fieldName)
                .doesNotContain(userIdStr);
        if (rawToken != null && !rawToken.isBlank()) {
            assertThat(text)
                    .as("Field '%s' must not expose reset token", fieldName)
                    .doesNotContain(rawToken);
        }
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

        String rawToken = insertResetToken(Instant.now().plusSeconds(900));
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);

        // First reset succeeds
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(rawToken, UPDATED_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        // DB used_at must be committed and non-null
        PasswordResetTokenEntity consumed = passwordResetTokenRepository.findByTokenHash(tokenHash).orElseThrow();
        assertThat(consumed.getUsedAt()).isNotNull();

        // Reusing the same token with a different password fails
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(rawToken, SECOND_ATTEMPT_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link has already been used. Please request a new one."));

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

        // Second attempted password must NOT work
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(testUser.getEmail(), SECOND_ATTEMPT_PASSWORD)))
                .andExpect(status().isUnauthorized());

        // First updated password still works
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(testUser.getEmail(), UPDATED_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void concurrentResetSubmissionsAllowExactlyOneSuccess() throws Exception {
        // Create an active refresh session so revocation can be asserted post-race
        MvcResult loginBefore = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(testUser.getEmail(), INITIAL_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        Cookie oldRefreshCookie = loginBefore.getResponse().getCookie("worksphere_refresh");
        assertThat(oldRefreshCookie).isNotNull();

        String rawToken = insertResetToken(Instant.now().plusSeconds(900));
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);

        int threads = 5;
        List<String> candidatePasswords = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            candidatePasswords.add("ConcurrentReset!Pass" + i + "_" + UUID.randomUUID().toString().substring(0, 6));
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {
                String pwd = candidatePasswords.get(i);
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    MvcResult result = mockMvc.perform(post("/api/auth/reset-password")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("""
                                            {"token":"%s","newPassword":"%s"}
                                            """.formatted(rawToken, pwd)))
                            .andReturn();
                    return result.getResponse().getStatus();
                }));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            int okCount = 0;
            int badRequestCount = 0;
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                int code = future.get(15, TimeUnit.SECONDS);
                statuses.add(code);
                if (code == 200) {
                    okCount++;
                } else if (code == 400) {
                    badRequestCount++;
                }
            }

            assertThat(okCount).as("Expected exactly one 200 among %s", statuses).isEqualTo(1);
            assertThat(badRequestCount).as("Expected all losers to return 400 among %s", statuses).isEqualTo(threads - 1);
        } finally {
            pool.shutdownNow();
        }

        // Token must be marked used and token_version incremented exactly once
        PasswordResetTokenEntity consumed = passwordResetTokenRepository.findByTokenHash(tokenHash).orElseThrow();
        assertThat(consumed.getUsedAt()).isNotNull();

        UserEntity reloaded = userRepository.findById(testUser.getId()).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isEqualTo(1);

        // Old refresh session is revoked
        Cookie csrf = fetchCsrfCookie();
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(oldRefreshCookie, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isUnauthorized());

        // Original password no longer matches
        assertThat(passwordEncoder.matches(INITIAL_PASSWORD, reloaded.getPasswordHash())).isFalse();

        // Exactly one candidate password matches the committed hash
        long matchingCandidates = candidatePasswords.stream()
                .filter(pwd -> passwordEncoder.matches(pwd, reloaded.getPasswordHash()))
                .count();
        assertThat(matchingCandidates).isEqualTo(1);
    }

    @Test
    void expiredAndInactiveTokensArePersistedAsUsedWithoutChangingPassword() throws Exception {
        // Expired token must be rejected AND marked used (committed)
        String expiredRaw = insertResetToken(Instant.now().minusSeconds(60));
        String expiredHash = TokenHashUtil.sha256Hex(expiredRaw);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(expiredRaw, UPDATED_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link has expired. Please request a new one."));

        PasswordResetTokenEntity expiredReloaded = passwordResetTokenRepository.findByTokenHash(expiredHash).orElseThrow();
        assertThat(expiredReloaded.getUsedAt()).isNotNull();

        // Completely invalid token rejected
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"completely-invalid-token","newPassword":"%s"}
                                """.formatted(UPDATED_PASSWORD)))
                .andExpect(status().isBadRequest());

        // Inactive user token must be permanently marked used even after reactivation
        String inactiveRaw = insertResetToken(Instant.now().plusSeconds(900));
        String inactiveHash = TokenHashUtil.sha256Hex(inactiveRaw);

        testUser.setActive(false);
        testUser = userRepository.save(testUser);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(inactiveRaw, UPDATED_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link is invalid."));

        PasswordResetTokenEntity inactiveReloaded = passwordResetTokenRepository.findByTokenHash(inactiveHash).orElseThrow();
        assertThat(inactiveReloaded.getUsedAt()).isNotNull();

        // Reactivate user — previously rejected token must STILL be permanently unusable
        testUser.setActive(true);
        testUser = userRepository.save(testUser);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(inactiveRaw, UPDATED_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link has already been used. Please request a new one."));

        // Password must remain unchanged throughout
        UserEntity userAfter = userRepository.findById(testUser.getId()).orElseThrow();
        assertThat(passwordEncoder.matches(INITIAL_PASSWORD, userAfter.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(UPDATED_PASSWORD, userAfter.getPasswordHash())).isFalse();
    }

    @Test
    void validateEndpointIsReadOnlyEnforcesStatesAndLeaksNoPersonalInfo() throws Exception {
        // GET must not be allowed
        mockMvc.perform(get("/api/auth/reset-password/validate"))
                .andExpect(status().isUnauthorized());

        // 1. Valid unused unexpired active-user token -> 200 OK, remains unused
        String validRaw = insertResetToken(Instant.now().plusSeconds(900));
        String validHash = TokenHashUtil.sha256Hex(validRaw);

        MvcResult validResult = mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(validRaw)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andReturn();
        assertNoPiiLeak(validResult.getResponse().getContentAsString(), validRaw, true);
        assertThat(passwordResetTokenRepository.findByTokenHash(validHash).orElseThrow().getUsedAt()).isNull();

        // 2. Invalid token -> 400
        String invalidRaw = "nonexistent-reset-token-" + UUID.randomUUID();
        MvcResult invalidResult = mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(invalidRaw)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertNoPiiLeak(invalidResult.getResponse().getContentAsString(), invalidRaw, false);

        // 3. Expired token -> 400, remains untouched (read-only)
        String expiredRaw = insertResetToken(Instant.now().minusSeconds(60));
        String expiredHash = TokenHashUtil.sha256Hex(expiredRaw);
        MvcResult expiredResult = mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(expiredRaw)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link has expired. Please request a new one."))
                .andReturn();
        assertNoPiiLeak(expiredResult.getResponse().getContentAsString(), expiredRaw, false);
        assertThat(passwordResetTokenRepository.findByTokenHash(expiredHash).orElseThrow().getUsedAt()).isNull();

        // 4. Already-used token -> 400
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(validRaw, UPDATED_PASSWORD)))
                .andExpect(status().isOk());

        MvcResult usedResult = mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(validRaw)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link has already been used. Please request a new one."))
                .andReturn();
        assertNoPiiLeak(usedResult.getResponse().getContentAsString(), validRaw, false);

        // 5. Inactive user token -> 400, remains untouched (read-only)
        String inactiveRaw = insertResetToken(Instant.now().plusSeconds(900));
        String inactiveHash = TokenHashUtil.sha256Hex(inactiveRaw);
        testUser.setActive(false);
        testUser = userRepository.save(testUser);

        MvcResult inactiveResult = mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(inactiveRaw)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link is invalid."))
                .andReturn();
        assertNoPiiLeak(inactiveResult.getResponse().getContentAsString(), inactiveRaw, false);
        assertThat(passwordResetTokenRepository.findByTokenHash(inactiveHash).orElseThrow().getUsedAt()).isNull();
    }
}
