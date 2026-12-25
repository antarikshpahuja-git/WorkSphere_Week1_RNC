package com.worksphere;

import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.ProjectRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.TaskJpaRepository;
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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Live PostgreSQL integration tests for Stage 4.4C Task API & locking behavior.
 * Cleans up all synthetic records in FK-safe order (tasks -> projects -> teams -> users).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.security.rate-limit.login.max-requests=1000",
        "app.security.rate-limit.refresh.max-requests=1000"
})
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class TaskIntegrationTest {

    private static final String TEST_PASS = "TaskIT!StrongPass2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TaskJpaRepository taskJpaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final List<Long> createdTaskIds = new ArrayList<>();
    private final List<Long> createdProjectIds = new ArrayList<>();
    private final List<Long> createdTeamIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    private UserEntity admin;
    private UserEntity managerA;
    private UserEntity managerB;
    private UserEntity empInTeamA;
    private UserEntity empOutsider;
    private UserEntity inactiveInTeamA;
    private ProjectEntity projA;
    private ProjectEntity projB;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        admin = saveUser(RoleName.ADMIN, "task.admin", true);
        managerA = saveUser(RoleName.MANAGER, "task.mgra", true);
        managerB = saveUser(RoleName.MANAGER, "task.mgrb", true);
        empInTeamA = saveUser(RoleName.EMPLOYEE, "task.empa", true);
        empOutsider = saveUser(RoleName.EMPLOYEE, "task.empout", true);
        inactiveInTeamA = saveUser(RoleName.EMPLOYEE, "task.inactive", false);

        TeamEntity teamA = saveTeam("TaskTeamA " + suffix, managerA, List.of(empInTeamA, inactiveInTeamA));
        TeamEntity teamB = saveTeam("TaskTeamB " + suffix, managerB, List.of(empOutsider));

        projA = saveProject("TaskProjA", teamA);
        projB = saveProject("TaskProjB", teamB);
    }

    @AfterEach
    void tearDown() {
        for (Long id : createdTaskIds) {
            if (taskJpaRepository.existsById(id)) taskJpaRepository.deleteById(id);
        }
        createdTaskIds.clear();
        for (Long id : createdProjectIds) {
            if (projectRepository.existsById(id)) projectRepository.deleteById(id);
        }
        createdProjectIds.clear();
        for (Long id : createdTeamIds) {
            if (teamRepository.existsById(id)) teamRepository.deleteById(id);
        }
        createdTeamIds.clear();
        for (Long id : createdUserIds) {
            if (userRepository.existsById(id)) userRepository.deleteById(id);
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

    private TeamEntity saveTeam(String name, UserEntity manager, List<UserEntity> members) {
        TeamEntity t = new TeamEntity();
        t.setName(name);
        t.setManager(manager);
        t.getMembers().addAll(members);
        TeamEntity saved = teamRepository.save(t);
        createdTeamIds.add(saved.getId());
        return saved;
    }

    private ProjectEntity saveProject(String name, TeamEntity team) {
        ProjectEntity p = new ProjectEntity();
        p.setName(name);
        p.setTeam(team);
        ProjectEntity saved = projectRepository.save(p);
        createdProjectIds.add(saved.getId());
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

    private Long createTaskViaApi(String token, Long projectId, Long assignedToId, String title) throws Exception {
        String assigneeJson = assignedToId == null ? "null" : String.valueOf(assignedToId);
        // Include spoofed createdById to verify backend ignores it
        String body = """
                {
                  "projectId": %d,
                  "assignedToId": %s,
                  "createdById": 999999,
                  "title": "%s",
                  "description": "Initial description",
                  "priority": "HIGH",
                  "status": "TODO",
                  "dueDate": "2027-02-20"
                }
                """.formatted(projectId, assigneeJson, title);
        MvcResult res = mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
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
        createdTaskIds.add(id);
        return id;
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tasks/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/tasks/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/tasks/1/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/tasks/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void fullCrudPersistenceLockingAndUnassignWorkForAdminAndManager() throws Exception {
        String adminToken = loginToken(admin.getEmail());
        String mgrAToken = loginToken(managerA.getEmail());

        Long taskAId = createTaskViaApi(mgrAToken, projA.getId(), empInTeamA.getId(), "Team A Task");
        Long taskBId = createTaskViaApi(adminToken, projB.getId(), empOutsider.getId(), "Team B Task");

        // Verify createdBy came from authenticated Manager A, not spoofed 999999
        mockMvc.perform(get("/api/tasks/" + taskAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdById").value(managerA.getId()))
                .andExpect(jsonPath("$.assignedToId").value(empInTeamA.getId()))
                .andExpect(jsonPath("$.projectId").value(projA.getId()));

        // Admin sees both tasks
        mockMvc.perform(get("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(taskAId.intValue())))
                .andExpect(jsonPath("$[*].id", hasItem(taskBId.intValue())));

        // Manager A sees only Task A and is denied Task B (IDOR)
        mockMvc.perform(get("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(taskAId.intValue())))
                .andExpect(jsonPath("$[*].id", not(hasItem(taskBId.intValue()))));
        mockMvc.perform(get("/api/tasks/" + taskBId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/tasks/" + taskBId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());

        // Manager A cannot move taskA into projB -> 400
        mockMvc.perform(put("/api/tasks/" + taskAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":" + projB.getId() + ",\"assignedToId\":null,\"title\":\"Moved\",\"description\":\"x\",\"priority\":\"LOW\",\"status\":\"TODO\",\"dueDate\":\"2027-03-01\"}"))
                .andExpect(status().isBadRequest());

        // PUT full update with assignedToId: null unassigns both assignedTo & assignedToId
        mockMvc.perform(put("/api/tasks/" + taskAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedToId\":null,\"title\":\"Updated Task A\",\"description\":\"New desc\",\"priority\":\"LOW\",\"status\":\"IN_PROGRESS\",\"dueDate\":\"2027-03-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Task A"))
                .andExpect(jsonPath("$.assignedTo", nullValue()))
                .andExpect(jsonPath("$.assignedToId", nullValue()))
                .andExpect(jsonPath("$.createdById").value(managerA.getId()));

        // Assignee validation: inactive & non-member rejected -> 400; ghost project -> 404
        mockMvc.perform(post("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":" + projA.getId() + ",\"assignedToId\":" + inactiveInTeamA.getId() + ",\"title\":\"Bad\",\"priority\":\"LOW\",\"status\":\"TODO\",\"dueDate\":\"2027-03-01\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":" + projA.getId() + ",\"assignedToId\":" + empOutsider.getId() + ",\"title\":\"Outsider\",\"priority\":\"LOW\",\"status\":\"TODO\",\"dueDate\":\"2027-03-01\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":99999999,\"title\":\"Ghost\",\"priority\":\"LOW\",\"status\":\"TODO\",\"dueDate\":\"2027-03-01\"}"))
                .andExpect(status().isNotFound());

        // Missing dueDate -> 400
        mockMvc.perform(post("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":" + projA.getId() + ",\"title\":\"No Due\",\"priority\":\"LOW\",\"status\":\"TODO\"}"))
                .andExpect(status().isBadRequest());

        // Delete task -> 204; subsequent GET -> 404
        mockMvc.perform(delete("/api/tasks/" + taskAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/tasks/" + taskAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void employeeCanOnlyViewAndUpdateStatusOnOwnAssignedTasks() throws Exception {
        String mgrAToken = loginToken(managerA.getEmail());
        String mgrBToken = loginToken(managerB.getEmail());
        String empAToken = loginToken(empInTeamA.getEmail());

        Long ownTaskId = createTaskViaApi(mgrAToken, projA.getId(), empInTeamA.getId(), "Emp A Own Task");
        Long otherTaskId = createTaskViaApi(mgrBToken, projB.getId(), empOutsider.getId(), "Other Task");

        // Employee sees ONLY own task
        mockMvc.perform(get("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + empAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(ownTaskId));

        // Employee updates status on own task; all other fields unchanged
        mockMvc.perform(patch("/api/tasks/" + ownTaskId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\",\"title\":\"Hacked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.title").value("Emp A Own Task"))
                .andExpect(jsonPath("$.description").value("Initial description"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.dueDate").value("2027-02-20"));

        // Forbidden operations for employee
        mockMvc.perform(get("/api/tasks/" + otherTaskId).header(HttpHeaders.AUTHORIZATION, "Bearer " + empAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/tasks/" + otherTaskId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer " + empAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":" + projA.getId() + ",\"title\":\"No\",\"priority\":\"LOW\",\"status\":\"TODO\",\"dueDate\":\"2027-02-20\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/tasks/" + ownTaskId).header(HttpHeaders.AUTHORIZATION, "Bearer " + empAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hack\",\"priority\":\"LOW\",\"status\":\"DONE\",\"dueDate\":\"2027-02-20\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/tasks/" + ownTaskId).header(HttpHeaders.AUTHORIZATION, "Bearer " + empAToken))
                .andExpect(status().isForbidden());
    }
}
