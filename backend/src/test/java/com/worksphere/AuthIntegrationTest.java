package com.worksphere;

import com.worksphere.entity.RefreshTokenEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.TokenHashUtil;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
 * Full end-to-end authentication tests against real PostgreSQL.
 * Cleans up its own synthetic test user after each test method.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.security.rate-limit.login.max-requests=1000",
        "app.security.rate-limit.refresh.max-requests=1000"
})
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class AuthIntegrationTest {

    private static final String TEST_PASSWORD = "TestAuth!Password987";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserEntity testUser;

    @BeforeEach
    void setUp() {
        RoleEntity employeeRole = roleRepository.findByName(RoleName.EMPLOYEE).orElseThrow();
        UserEntity user = new UserEntity();
        user.setFullName("Auth IT User");
        user.setEmail("auth.it." + UUID.randomUUID() + "@worksphere.local");
        user.setPasswordHash(passwordEncoder.encode(TEST_PASSWORD));
        user.setRole(employeeRole);
        user.setJobTitle("Engineer");
        user.setActive(true);
        user.setTokenVersion(0);
        testUser = userRepository.save(user);
    }

    @AfterEach
    void tearDown() {
        if (testUser != null && testUser.getId() != null) {
            userRepository.deleteById(testUser.getId());
        }
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = res.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        return xsrf;
    }

    private MvcResult performLogin(String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private static String extractJsonField(String json, String field) {
        String marker = "\"" + field + "\":\"";
        int start = json.indexOf(marker);
        assertThat(start).as("JSON field %s missing in %s", field, json).isGreaterThanOrEqualTo(0);
        int valueStart = start + marker.length();
        int valueEnd = json.indexOf('"', valueStart);
        return json.substring(valueStart, valueEnd);
    }

    @Test
    void loginReturnsJwtAndHashedRefreshCookieAndMeSucceeds() throws Exception {
        MvcResult loginResult = performLogin(testUser.getEmail(), TEST_PASSWORD);
        assertThat(loginResult.getResponse().getStatus()).isEqualTo(200);

        String responseBody = loginResult.getResponse().getContentAsString();
        assertThat(responseBody).doesNotContain(TEST_PASSWORD);
        assertThat(responseBody).doesNotContain("passwordHash");

        String accessToken = extractJsonField(responseBody, "accessToken");
        Cookie refreshCookie = loginResult.getResponse().getCookie("worksphere_refresh");
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.isHttpOnly()).isTrue();
        assertThat(refreshCookie.getPath()).isEqualTo("/api/auth");

        // Confirm PostgreSQL stores ONLY SHA-256 hash, never raw refresh token
        String expectedHash = TokenHashUtil.sha256Hex(refreshCookie.getValue());
        RefreshTokenEntity stored = refreshTokenRepository.findByTokenHash(expectedHash).orElseThrow();
        assertThat(stored.getTokenHash()).isNotEqualTo(refreshCookie.getValue());
        assertThat(stored.isRevoked()).isFalse();

        // /api/auth/me returns DB-backed identity and role
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(testUser.getEmail()))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));
    }

    @Test
    void invalidPasswordAndUnknownEmailReturnGeneric401() throws Exception {
        MvcResult wrongPass = performLogin(testUser.getEmail(), "WrongPassword123!");
        MvcResult unknown = performLogin("nonexistent." + UUID.randomUUID() + "@worksphere.local", "WrongPassword123!");

        assertThat(wrongPass.getResponse().getStatus()).isEqualTo(401);
        assertThat(unknown.getResponse().getStatus()).isEqualTo(401);
        assertThat(wrongPass.getResponse().getContentAsString()).contains("Invalid email or password.");
        assertThat(unknown.getResponse().getContentAsString()).contains("Invalid email or password.");
    }

    @Test
    void meRejectsUnauthenticatedAndInvalidatedTokenVersion() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        MvcResult loginResult = performLogin(testUser.getEmail(), TEST_PASSWORD);
        String accessToken = extractJsonField(loginResult.getResponse().getContentAsString(), "accessToken");

        // Simulate token-version bump (e.g., role change / password reset / forced logout)
        UserEntity reloaded = userRepository.findById(testUser.getId()).orElseThrow();
        reloaded.incrementTokenVersion();
        userRepository.save(reloaded);

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshEnforcesCsrfRotatesTokenAndDetectsReuse() throws Exception {
        MvcResult loginResult = performLogin(testUser.getEmail(), TEST_PASSWORD);
        String accessToken1 = extractJsonField(loginResult.getResponse().getContentAsString(), "accessToken");
        Cookie refresh1 = loginResult.getResponse().getCookie("worksphere_refresh");
        assertThat(refresh1).isNotNull();

        // Missing CSRF header -> 403 Forbidden
        mockMvc.perform(post("/api/auth/refresh").cookie(refresh1))
                .andExpect(status().isForbidden());

        Cookie xsrf = fetchCsrfCookie();

        // Valid rotation -> 200 OK with new refresh cookie
        MvcResult rotatedResult = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refresh1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andReturn();

        Cookie refresh2 = rotatedResult.getResponse().getCookie("worksphere_refresh");
        assertThat(refresh2).isNotNull();
        assertThat(refresh2.getValue()).isNotEqualTo(refresh1.getValue());

        // Old refresh1 token is revoked and linked to refresh2
        RefreshTokenEntity stored1 = refreshTokenRepository
                .findByTokenHash(TokenHashUtil.sha256Hex(refresh1.getValue()))
                .orElseThrow();
        assertThat(stored1.isRevoked()).isTrue();
        assertThat(stored1.getReplacedBy()).isNotNull();

        // Backdate revoked_at beyond the default 5-second grace window to verify reuse detection
        stored1.setRevokedAt(Instant.now().minusSeconds(6));
        refreshTokenRepository.saveAndFlush(stored1);

        // Reuse of old refresh1 after grace window -> 401, cookie cleared, entire family revoked, token_version incremented
        MvcResult reuseResult = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refresh1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized())
                .andReturn();
        assertThat(reuseResult.getResponse().getCookie("worksphere_refresh").getMaxAge()).isZero();

        List<RefreshTokenEntity> family = refreshTokenRepository.findAllByFamilyId(stored1.getFamilyId());
        assertThat(family).allMatch(RefreshTokenEntity::isRevoked);

        // Even refresh2 and accessToken1 are now dead!
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refresh2, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken1))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rapidReplayWithinGraceWindowAndConcurrentRecoveryMaintainSingleActiveLeaf() throws Exception {
        MvcResult loginResult = performLogin(testUser.getEmail(), TEST_PASSWORD);
        Cookie refresh1 = loginResult.getResponse().getCookie("worksphere_refresh");
        assertThat(refresh1).isNotNull();
        Cookie xsrf = fetchCsrfCookie();

        // Normal rotation: refresh1 -> refresh2
        MvcResult rot1 = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refresh1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andReturn();
        Cookie refresh2 = rot1.getResponse().getCookie("worksphere_refresh");
        assertThat(refresh2).isNotNull();

        RefreshTokenEntity stored1 = refreshTokenRepository
                .findByTokenHash(TokenHashUtil.sha256Hex(refresh1.getValue()))
                .orElseThrow();
        UUID familyId = stored1.getFamilyId();

        // Simulate 2 aborted rapid reloads replaying refresh1 within grace window
        MvcResult grace1 = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refresh1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andReturn();
        Cookie refresh3 = grace1.getResponse().getCookie("worksphere_refresh");
        assertThat(refresh3).isNotNull().extracting(Cookie::getValue).isNotEqualTo(refresh2.getValue());

        // Concurrent grace recovery with 3 simultaneous threads replaying refresh1
        ExecutorService executor = Executors.newFixedThreadPool(3);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < 3; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    MvcResult res = mockMvc.perform(post("/api/auth/refresh")
                                    .cookie(refresh1, xsrf)
                                    .header("X-XSRF-TOKEN", xsrf.getValue()))
                            .andReturn();
                    return res.getResponse().getStatus();
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            for (Future<Integer> future : futures) {
                assertThat(future.get(15, TimeUnit.SECONDS)).isEqualTo(200);
            }
        } finally {
            executor.shutdownNow();
        }

        // PostgreSQL must contain EXACTLY 1 active (non-revoked) leaf in the family
        List<RefreshTokenEntity> familyAfter = refreshTokenRepository.findAllByFamilyId(familyId);
        long activeCount = familyAfter.stream().filter(t -> !t.isRevoked()).count();
        assertThat(activeCount).isEqualTo(1L);

        // User's token_version must still be 0
        UserEntity reloaded = userRepository.findById(testUser.getId()).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isZero();

        // Logout immediately revokes the family; immediate replay of refresh1 AND refresh3 fails with 401
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(refresh1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refresh1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refresh3, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEnforcesCsrfRevokesSessionAndInvalidatesAccessToken() throws Exception {
        MvcResult loginResult = performLogin(testUser.getEmail(), TEST_PASSWORD);
        String accessToken = extractJsonField(loginResult.getResponse().getContentAsString(), "accessToken");
        Cookie refreshCookie = loginResult.getResponse().getCookie("worksphere_refresh");
        assertThat(refreshCookie).isNotNull();

        // Logout without CSRF -> 403
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(refreshCookie)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isForbidden());

        Cookie xsrf = fetchCsrfCookie();

        // Logout with CSRF -> 204, cookie cleared
        MvcResult logoutRes = mockMvc.perform(post("/api/auth/logout")
                        .cookie(refreshCookie, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(logoutRes.getResponse().getCookie("worksphere_refresh").getMaxAge()).isZero();

        // Access token rejected immediately after logout
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());

        // Refresh token rejected after logout
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refreshCookie, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
    }
}
