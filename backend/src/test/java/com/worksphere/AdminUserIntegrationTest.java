package com.worksphere;

import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end Admin User Management integration tests against real PostgreSQL.
 * Tracks and deletes only the synthetic users created during each test method.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.security.rate-limit.login.max-requests=1000",
        "app.security.rate-limit.refresh.max-requests=1000"
})
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class AdminUserIntegrationTest {

    private static final String TEST_PASS = "AdminIT!StrongPass2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final List<Long> createdUserIds = new ArrayList<>();
    private UserEntity adminUser;
    private UserEntity managerUser;
    private UserEntity employeeUser;

    @BeforeEach
    void setUp() {
        adminUser = saveUser(RoleName.ADMIN, "admin.it");
        managerUser = saveUser(RoleName.MANAGER, "mgr.it");
        employeeUser = saveUser(RoleName.EMPLOYEE, "emp.it");
    }

    @AfterEach
    void tearDown() {
        for (Long id : createdUserIds) {
            if (userRepository.existsById(id)) {
                userRepository.deleteById(id);
            }
        }
        createdUserIds.clear();
    }

    private UserEntity saveUser(RoleName roleName, String prefix) {
        RoleEntity role = roleRepository.findByName(roleName).orElseThrow();
        UserEntity u = new UserEntity();
        u.setFullName(prefix + " User");
        u.setEmail(prefix + "." + UUID.randomUUID() + "@worksphere.local");
        u.setPasswordHash(passwordEncoder.encode(TEST_PASS));
        u.setRole(role);
        u.setActive(true);
        u.setTokenVersion(0);
        UserEntity saved = userRepository.save(u);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private MvcResult login(String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private String loginAccessToken(String email) throws Exception {
        MvcResult res = login(email, TEST_PASS);
        assertThat(res.getResponse().getStatus()).isEqualTo(200);
        return extractJsonString(res.getResponse().getContentAsString(), "accessToken");
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        return res.getResponse().getCookie("XSRF-TOKEN");
    }

    private static String extractJsonString(String json, String field) {
        String marker = "\"" + field + "\":\"";
        int start = json.indexOf(marker);
        assertThat(start).isGreaterThanOrEqualTo(0);
        int valueStart = start + marker.length();
        return json.substring(valueStart, json.indexOf('"', valueStart));
    }

    private static Long extractJsonLong(String json, String field) {
        String marker = "\"" + field + "\":";
        int start = json.indexOf(marker);
        assertThat(start).isGreaterThanOrEqualTo(0);
        int valueStart = start + marker.length();
        int end = valueStart;
        while (end < json.length() && Character.isDigit(json.charAt(end))) {
            end++;
        }
        return Long.parseLong(json.substring(valueStart, end));
    }

    @Test
    void nonAdminRolesAndUnauthenticatedAreDenied() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());

        String mgrToken = loginAccessToken(managerUser.getEmail());
        String empToken = loginAccessToken(employeeUser.getEmail());

        mockMvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/users/" + employeeUser.getId() + "/role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/users/" + employeeUser.getId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesListsGetsAndRejectsDuplicateOrInvalidUser() throws Exception {
        String adminToken = loginAccessToken(adminUser.getEmail());
        String newEmail = "created." + UUID.randomUUID() + "@worksphere.local";
        String rawPass = "Created!Pass2026Strong";

        // Include spoofed restricted fields to confirm they are ignored
        String createPayload = """
                {
                  "fullName": "Created Manager",
                  "email": "%s",
                  "password": "%s",
                  "role": "MANAGER",
                  "jobTitle": "Lead",
                  "tokenVersion": 99,
                  "active": false
                }
                """.formatted(newEmail, rawPass);

        MvcResult createdRes = mockMvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(newEmail))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        String createdJson = createdRes.getResponse().getContentAsString();
        assertThat(createdJson).doesNotContain(rawPass).doesNotContain("passwordHash").doesNotContain("tokenVersion");
        Long createdId = extractJsonLong(createdJson, "id");
        createdUserIds.add(createdId);

        // Confirm password is BCrypt-hashed and tokenVersion remained 0 in PostgreSQL
        UserEntity persisted = userRepository.findById(createdId).orElseThrow();
        assertThat(passwordEncoder.matches(rawPass, persisted.getPasswordHash())).isTrue();
        assertThat(persisted.getTokenVersion()).isZero();
        assertThat(persisted.isActive()).isTrue();

        // Get by ID & list
        mockMvc.perform(get("/api/admin/users/" + createdId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(newEmail));

        mockMvc.perform(get("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // Duplicate email -> 409
        mockMvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isConflict());

        // Invalid role -> 400
        mockMvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Bad\",\"email\":\"bad@worksphere.local\",\"password\":\"StrongPass!2026\",\"role\":\"SUPERUSER\"}"))
                .andExpect(status().isBadRequest());

        // Weak password -> 400
        mockMvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Weak\",\"email\":\"weak@worksphere.local\",\"password\":\"short\",\"role\":\"EMPLOYEE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void roleChangeInvalidatesExistingAccessAndRefreshTokens() throws Exception {
        String adminToken = loginAccessToken(adminUser.getEmail());

        MvcResult empLogin = login(employeeUser.getEmail(), TEST_PASS);
        String empToken = extractJsonString(empLogin.getResponse().getContentAsString(), "accessToken");
        Cookie empRefresh = empLogin.getResponse().getCookie("worksphere_refresh");
        Cookie xsrf = fetchCsrfCookie();

        mockMvc.perform(patch("/api/admin/users/" + employeeUser.getId() + "/role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"));

        // Old access token rejected
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isUnauthorized());

        // Old refresh token rejected
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(empRefresh, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deactivationInvalidatesSessionsBlocksLoginAndPreventsSelfDeactivation() throws Exception {
        String adminToken = loginAccessToken(adminUser.getEmail());

        // Self-deactivation rejected with 400
        mockMvc.perform(patch("/api/admin/users/" + adminUser.getId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isBadRequest());

        MvcResult mgrLogin = login(managerUser.getEmail(), TEST_PASS);
        String mgrToken = extractJsonString(mgrLogin.getResponse().getContentAsString(), "accessToken");
        Cookie mgrRefresh = mgrLogin.getResponse().getCookie("worksphere_refresh");
        Cookie xsrf = fetchCsrfCookie();

        // Deactivate manager -> 200
        mockMvc.perform(patch("/api/admin/users/" + managerUser.getId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // Existing access token, refresh token, and fresh login all return 401
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(mgrRefresh, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
        assertThat(login(managerUser.getEmail(), TEST_PASS).getResponse().getStatus()).isEqualTo(401);
    }
}
