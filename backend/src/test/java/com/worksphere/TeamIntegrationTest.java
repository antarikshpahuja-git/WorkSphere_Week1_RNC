package com.worksphere;

import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserRepository;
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
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end Teams API and Team Membership integration tests against real PostgreSQL.
 * Cleans up only synthetic teams and users created during each test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.security.rate-limit.login.max-requests=1000",
        "app.security.rate-limit.refresh.max-requests=1000"
})
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class TeamIntegrationTest {

    private static final String TEST_PASS = "TeamIT!StrongPass2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final List<Long> createdTeamIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    private UserEntity admin;
    private UserEntity managerA;
    private UserEntity managerB;
    private UserEntity employee;
    private UserEntity inactiveEmployee;

    @BeforeEach
    void setUp() {
        admin = saveUser(RoleName.ADMIN, "team.admin", true);
        managerA = saveUser(RoleName.MANAGER, "team.mgra", true);
        managerB = saveUser(RoleName.MANAGER, "team.mgrb", true);
        employee = saveUser(RoleName.EMPLOYEE, "team.emp", true);
        inactiveEmployee = saveUser(RoleName.EMPLOYEE, "team.inactive", false);
    }

    @AfterEach
    void tearDown() {
        for (Long teamId : createdTeamIds) {
            if (teamRepository.existsById(teamId)) {
                teamRepository.deleteById(teamId);
            }
        }
        createdTeamIds.clear();
        for (Long userId : createdUserIds) {
            if (userRepository.existsById(userId)) {
                userRepository.deleteById(userId);
            }
        }
        createdUserIds.clear();
    }

    private UserEntity saveUser(RoleName roleName, String prefix, boolean active) {
        RoleEntity role = roleRepository.findByName(roleName).orElseThrow();
        UserEntity u = new UserEntity();
        u.setFullName(prefix + " User");
        u.setEmail(prefix + "." + UUID.randomUUID() + "@worksphere.local");
        u.setPasswordHash(passwordEncoder.encode(TEST_PASS));
        u.setRole(role);
        u.setActive(active);
        u.setTokenVersion(0);
        UserEntity saved = userRepository.save(u);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private String loginToken(String email) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, TEST_PASS);
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        String json = res.getResponse().getContentAsString();
        String marker = "\"accessToken\":\"";
        int start = json.indexOf(marker) + marker.length();
        return json.substring(start, json.indexOf('"', start));
    }

    private Long createTeamAsAdmin(String adminToken, String name, Long managerId) throws Exception {
        String managerJson = managerId == null ? "null" : String.valueOf(managerId);
        String body = """
                {"name":"%s","description":"Integration test team","managerId":%s}
                """.formatted(name, managerJson);
        MvcResult res = mockMvc.perform(post("/api/teams")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String json = res.getResponse().getContentAsString();
        String marker = "\"id\":";
        int start = json.indexOf(marker) + marker.length();
        int end = start;
        while (end < json.length() && Character.isDigit(json.charAt(end))) {
            end++;
        }
        Long id = Long.parseLong(json.substring(start, end));
        createdTeamIds.add(id);
        return id;
    }

    @Test
    void unauthenticatedAndEmployeeRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/teams")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/teams")).andExpect(status().isUnauthorized());

        String empToken = loginToken(employee.getEmail());
        mockMvc.perform(get("/api/teams").header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams/1/members").header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams").header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Nope\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void crossManagerIdorAndWriteRestrictionsAreEnforced() throws Exception {
        String adminToken = loginToken(admin.getEmail());
        String mgrAToken = loginToken(managerA.getEmail());

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Long teamAId = createTeamAsAdmin(adminToken, "Team A " + suffix, managerA.getId());
        Long teamBId = createTeamAsAdmin(adminToken, "Team B " + suffix, managerB.getId());
        Long unassignedTeamId = createTeamAsAdmin(adminToken, "Team Unassigned " + suffix, null);

        // Manager A lists only Team A
        mockMvc.perform(get("/api/teams").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(teamAId.intValue())))
                .andExpect(jsonPath("$[*].id", not(hasItem(teamBId.intValue()))))
                .andExpect(jsonPath("$[*].id", not(hasItem(unassignedTeamId.intValue()))));

        // Manager A can view own team and members
        mockMvc.perform(get("/api/teams/" + teamAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerId").value(managerA.getId()));
        mockMvc.perform(get("/api/teams/" + teamAId + "/members").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk());

        // Cross-manager IDOR blocked with 403
        mockMvc.perform(get("/api/teams/" + teamBId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams/" + teamBId + "/members").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams/" + unassignedTeamId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());

        // Manager cannot create teams or mutate membership
        mockMvc.perform(post("/api/teams").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Mgr Team\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams/" + teamAId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + employee.getId() + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/teams/" + teamAId + "/members/" + employee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminManagesTeamsAndMembershipWithConstraintsAndSafeResponses() throws Exception {
        String adminToken = loginToken(admin.getEmail());
        String teamName = "Platform " + UUID.randomUUID().toString().substring(0, 8);
        Long teamId = createTeamAsAdmin(adminToken, teamName, managerA.getId());

        // Duplicate name (case-insensitive) -> 409
        mockMvc.perform(post("/api/teams")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + teamName.toLowerCase() + "\"}"))
                .andExpect(status().isConflict());

        // Non-manager managerId -> 400
        mockMvc.perform(post("/api/teams")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad Mgr Team " + UUID.randomUUID().toString().substring(0, 6) + "\",\"managerId\":" + employee.getId() + "}"))
                .andExpect(status().isBadRequest());

        // Add active member -> 201
        MvcResult addRes = mockMvc.perform(post("/api/teams/" + teamId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + employee.getId() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(employee.getId()))
                .andReturn();
        assertThat(addRes.getResponse().getContentAsString())
                .doesNotContain("passwordHash")
                .doesNotContain("tokenVersion");

        // Duplicate member -> 409
        mockMvc.perform(post("/api/teams/" + teamId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + employee.getId() + "}"))
                .andExpect(status().isConflict());

        // Inactive user -> 400
        mockMvc.perform(post("/api/teams/" + teamId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + inactiveEmployee.getId() + "}"))
                .andExpect(status().isBadRequest());

        // Member count reflected on GET /api/teams/{id}
        mockMvc.perform(get("/api/teams/" + teamId).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberCount").value(1));

        // Remove member -> 204; repeat -> 404
        mockMvc.perform(delete("/api/teams/" + teamId + "/members/" + employee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/teams/" + teamId + "/members/" + employee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminCanAssignChangeAndRemoveTeamManagerWhileNonAdminsAreForbidden() throws Exception {
        String adminToken = loginToken(admin.getEmail());
        String mgrAToken = loginToken(managerA.getEmail());
        String empToken = loginToken(employee.getEmail());
        UserEntity inactiveMgr = saveUser(RoleName.MANAGER, "team.inactivemgr", false);

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Long teamId = createTeamAsAdmin(adminToken, "Dev Team " + suffix, null);

        // Add an existing member to confirm manager changes never alter membership
        mockMvc.perform(post("/api/teams/" + teamId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + employee.getId() + "}"))
                .andExpect(status().isCreated());

        // Unauthenticated, EMPLOYEE, and MANAGER cannot assign managers
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":" + managerA.getId() + "}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":" + managerA.getId() + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":" + managerA.getId() + "}"))
                .andExpect(status().isForbidden());

        // Invalid manager assignments rejected
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":" + employee.getId() + "}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":" + inactiveMgr.getId() + "}"))
                .andExpect(status().isBadRequest());

        // ADMIN assigns managerA -> persisted & memberCount preserved & managerA gains visibility
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":" + managerA.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerId").value(managerA.getId()))
                .andExpect(jsonPath("$.memberCount").value(1));

        mockMvc.perform(get("/api/teams/" + teamId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerId").value(managerA.getId()));

        // ADMIN changes manager to managerB -> managerA immediately loses access
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":" + managerB.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerId").value(managerB.getId()))
                .andExpect(jsonPath("$.memberCount").value(1));

        mockMvc.perform(get("/api/teams/" + teamId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());

        // ADMIN unassigns manager (null) -> managerB loses access and memberCount stays 1
        mockMvc.perform(patch("/api/teams/" + teamId + "/manager")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerId").isEmpty())
                .andExpect(jsonPath("$.memberCount").value(1));

        String mgrBToken = loginToken(managerB.getEmail());
        mockMvc.perform(get("/api/teams/" + teamId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrBToken))
                .andExpect(status().isForbidden());
    }
}
