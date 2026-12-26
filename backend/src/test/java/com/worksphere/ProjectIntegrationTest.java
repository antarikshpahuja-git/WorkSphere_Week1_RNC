package com.worksphere;

import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TaskEntity;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;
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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end Projects API integration tests against real PostgreSQL.
 * Cleans up all synthetic rows in FK-safe order (tasks -> projects -> teams -> users).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.security.rate-limit.login.max-requests=1000",
        "app.security.rate-limit.refresh.max-requests=1000"
})
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class ProjectIntegrationTest {

    private static final String TEST_PASS = "ProjectIT!StrongPass2026";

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
    private UserEntity employee1;
    private UserEntity employee2;
    private TeamEntity teamA;
    private TeamEntity teamB;
    private TeamEntity unassignedTeam;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        admin = saveUser(RoleName.ADMIN, "proj.admin");
        managerA = saveUser(RoleName.MANAGER, "proj.mgra");
        managerB = saveUser(RoleName.MANAGER, "proj.mgrb");
        employee1 = saveUser(RoleName.EMPLOYEE, "proj.emp1");
        employee2 = saveUser(RoleName.EMPLOYEE, "proj.emp2");

        teamA = saveTeam("ProjTeamA " + suffix, managerA, List.of(employee1, employee2));
        teamB = saveTeam("ProjTeamB " + suffix, managerB, List.of());
        unassignedTeam = saveTeam("ProjTeamUnassigned " + suffix, null, List.of());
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

    private TeamEntity saveTeam(String name, UserEntity manager, List<UserEntity> members) {
        TeamEntity t = new TeamEntity();
        t.setName(name);
        t.setManager(manager);
        t.getMembers().addAll(members);
        TeamEntity saved = teamRepository.save(t);
        createdTeamIds.add(saved.getId());
        return saved;
    }

    private void saveTask(ProjectEntity project, UserEntity assignee, UserEntity creator, String title) {
        TaskEntity tk = new TaskEntity();
        tk.setTitle(title);
        tk.setDescription("Visibility test task");
        tk.setProject(project);
        tk.setAssignedTo(assignee);
        tk.setCreatedBy(creator);
        tk.setPriority(Priority.MEDIUM);
        tk.setStatus(TaskStatus.TODO);
        tk.setDueDate(LocalDate.of(2027, 2, 15));
        TaskEntity saved = taskJpaRepository.save(tk);
        createdTaskIds.add(saved.getId());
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

    private Long createProjectViaApi(String token, Long teamId, String name) throws Exception {
        String body = """
                {"teamId":%d,"name":"%s","description":"Integration test project"}
                """.formatted(teamId, name);
        MvcResult res = mockMvc.perform(post("/api/projects")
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
        createdProjectIds.add(id);
        return id;
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/projects")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/projects")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminAndManagerCreationOwnershipAndValidationRulesWork() throws Exception {
        String adminToken = loginToken(admin.getEmail());
        String mgrAToken = loginToken(managerA.getEmail());

        Long projAId = createProjectViaApi(mgrAToken, teamA.getId(), "Alpha Project");
        Long projBId = createProjectViaApi(adminToken, teamB.getId(), "Alpha Project"); // same name, different team -> 201
        Long projUnassignedId = createProjectViaApi(adminToken, unassignedTeam.getId(), "Unassigned Project");

        // Admin sees all three
        mockMvc.perform(get("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(projAId.intValue())))
                .andExpect(jsonPath("$[*].id", hasItem(projBId.intValue())))
                .andExpect(jsonPath("$[*].id", hasItem(projUnassignedId.intValue())));

        // Manager A sees only projA
        mockMvc.perform(get("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(projAId.intValue())))
                .andExpect(jsonPath("$[*].id", not(hasItem(projBId.intValue()))))
                .andExpect(jsonPath("$[*].id", not(hasItem(projUnassignedId.intValue()))));

        // Cross-manager & unassigned reads -> 403
        mockMvc.perform(get("/api/projects/" + projBId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projUnassignedId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());

        // Manager A blocked from creating in teamB or unassigned team -> 403
        mockMvc.perform(post("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamB.getId() + ",\"name\":\"Forbidden\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + unassignedTeam.getId() + ",\"name\":\"Forbidden2\"}"))
                .andExpect(status().isForbidden());

        // Duplicate name in same team (case-insensitive) -> 409
        mockMvc.perform(post("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamA.getId() + ",\"name\":\"alpha project\"}"))
                .andExpect(status().isConflict());

        // Invalid teamId -> 404
        mockMvc.perform(post("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":99999999,\"name\":\"Ghost Team Project\"}"))
                .andExpect(status().isNotFound());

        // Invalid progress & inverted date range -> 400
        mockMvc.perform(post("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamA.getId() + ",\"name\":\"Bad Progress\",\"progress\":150}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamA.getId() + ",\"name\":\"Bad Dates\",\"startDate\":\"2027-03-10\",\"endDate\":\"2027-03-01\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void employeeSeesOnlyProjectsWithAssignedTasksEvenWithinSameTeam() throws Exception {
        String mgrAToken = loginToken(managerA.getEmail());
        String emp1Token = loginToken(employee1.getEmail());
        String emp2Token = loginToken(employee2.getEmail());

        Long projWithTaskId = createProjectViaApi(mgrAToken, teamA.getId(), "Assigned Project");
        Long projSameTeamNoTaskId = createProjectViaApi(mgrAToken, teamA.getId(), "Unrelated Same Team Project");

        ProjectEntity projWithTask = projectRepository.findById(projWithTaskId).orElseThrow();
        saveTask(projWithTask, employee1, managerA, "Employee 1 task");

        // Employee 1 sees ONLY projWithTask
        mockMvc.perform(get("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(projWithTaskId));

        mockMvc.perform(get("/api/projects/" + projWithTaskId).header(HttpHeaders.AUTHORIZATION, "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Assigned Project"));

        // Same team, no assigned task -> 403
        mockMvc.perform(get("/api/projects/" + projSameTeamNoTaskId).header(HttpHeaders.AUTHORIZATION, "Bearer " + emp1Token))
                .andExpect(status().isForbidden());

        // Employee 2 has zero assigned tasks -> empty list & 403 on projWithTask
        mockMvc.perform(get("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + emp2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/projects/" + projWithTaskId).header(HttpHeaders.AUTHORIZATION, "Bearer " + emp2Token))
                .andExpect(status().isForbidden());

        // Employee cannot create projects -> 403
        mockMvc.perform(post("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamA.getId() + ",\"name\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());
    }

    private Long createTaskViaApi(String token, Long projectId, String title, String status) throws Exception {
        String body = """
                {"projectId":%d,"title":"%s","description":"Progress IT","priority":"MEDIUM","status":"%s","dueDate":"2027-02-20"}
                """.formatted(projectId, title, status);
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
    void dynamicProjectProgressReflectsTaskLifecycleIndependentlyPerProject() throws Exception {
        String mgrAToken = loginToken(managerA.getEmail());

        Long projAId = createProjectViaApi(mgrAToken, teamA.getId(), "Progress Alpha");
        Long projBId = createProjectViaApi(mgrAToken, teamA.getId(), "Progress Beta");

        // No tasks -> 0%
        mockMvc.perform(get("/api/projects/" + projAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(0));

        // Add 1 TODO + 1 IN_PROGRESS + 1 DONE to projA -> (1 + 0.5) / 3 = 50%
        Long todoTaskId = createTaskViaApi(mgrAToken, projAId, "Task Todo", "TODO");
        createTaskViaApi(mgrAToken, projAId, "Task In Progress", "IN_PROGRESS");
        createTaskViaApi(mgrAToken, projAId, "Task Done", "DONE");

        // Add 1 DONE to projB -> 100% (independent from projA)
        createTaskViaApi(mgrAToken, projBId, "Beta Done", "DONE");

        mockMvc.perform(get("/api/projects/" + projAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(50));
        mockMvc.perform(get("/api/projects/" + projBId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(100));

        // listProjects returns independent computed progress for both projects
        mockMvc.perform(get("/api/projects").header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + projAId + ")].progress", hasItem(50)))
                .andExpect(jsonPath("$[?(@.id==" + projBId + ")].progress", hasItem(100)));

        // Move TODO -> DONE on projA -> (2 + 0.5) / 3 = 83%
        mockMvc.perform(patch("/api/tasks/" + todoTaskId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/projects/" + projAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(83));

        // Delete the moved DONE task -> remaining 1 DONE + 1 IN_PROGRESS = 1.5 / 2 = 75%
        mockMvc.perform(delete("/api/tasks/" + todoTaskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isNoContent());
        createdTaskIds.remove(todoTaskId);

        mockMvc.perform(get("/api/projects/" + projAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(75));
    }
}
