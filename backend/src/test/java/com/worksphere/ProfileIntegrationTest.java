package com.worksphere;

import com.worksphere.entity.AvatarPreset;
import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.ProjectStatus;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.TaskEntity;
import com.worksphere.entity.TeamEntity;
import com.worksphere.entity.ThemePreference;
import com.worksphere.entity.UserEntity;
import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;
import com.worksphere.repository.ProjectRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.TaskJpaRepository;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserAvatarRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.service.AvatarImageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end PostgreSQL integration tests for Stage 2B profile avatar and theme APIs.
 * Cleans up strictly its own synthetic rows after each test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.security.rate-limit.login.max-requests=1000",
        "app.security.rate-limit.refresh.max-requests=1000",
        "app.security.rate-limit.avatar-upload.max-requests=1000"
})
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class ProfileIntegrationTest {

    private static final String TEST_PASSWORD = "ProfileIT!StrongPassword1";
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAvatarRepository userAvatarRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TaskJpaRepository taskJpaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserEntity adminUser;
    private UserEntity managerUser;
    private UserEntity teamEmployee;
    private UserEntity outsiderEmployee;
    private TeamEntity managedTeam;
    private ProjectEntity managedProject;
    private TaskEntity assignedTask;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        RoleEntity adminRole = roleRepository.findByName(RoleName.ADMIN).orElseThrow();
        RoleEntity managerRole = roleRepository.findByName(RoleName.MANAGER).orElseThrow();
        RoleEntity employeeRole = roleRepository.findByName(RoleName.EMPLOYEE).orElseThrow();

        adminUser = saveUser("Profile Admin", "prof.admin." + suffix + "@worksphere.local", adminRole);
        managerUser = saveUser("Profile Manager", "prof.mgr." + suffix + "@worksphere.local", managerRole);
        teamEmployee = saveUser("Team Employee", "prof.emp." + suffix + "@worksphere.local", employeeRole);
        outsiderEmployee = saveUser("Outsider Employee", "prof.out." + suffix + "@worksphere.local", employeeRole);

        TeamEntity team = new TeamEntity();
        team.setName("Profile Team " + suffix);
        team.setDescription("Integration test team");
        team.setManager(managerUser);
        team.getMembers().add(teamEmployee);
        managedTeam = teamRepository.save(team);

        ProjectEntity project = new ProjectEntity();
        project.setTeam(managedTeam);
        project.setName("Profile Project " + suffix);
        project.setStatus(ProjectStatus.ACTIVE);
        project.setProgress(0);
        managedProject = projectRepository.save(project);

        TaskEntity task = new TaskEntity();
        task.setProject(managedProject);
        task.setTitle("Profile Task " + suffix);
        task.setDescription("Task linking manager creator and employee assignee");
        task.setAssignedTo(teamEmployee);
        task.setCreatedBy(managerUser);
        task.setPriority(Priority.MEDIUM);
        task.setStatus(TaskStatus.TODO);
        task.setDueDate(LocalDate.now().plusDays(7));
        assignedTask = taskJpaRepository.save(task);
    }

    @AfterEach
    void tearDown() {
        if (assignedTask != null && assignedTask.getId() != null) {
            taskJpaRepository.deleteById(assignedTask.getId());
        }
        if (managedProject != null && managedProject.getId() != null) {
            projectRepository.deleteById(managedProject.getId());
        }
        if (managedTeam != null && managedTeam.getId() != null) {
            teamRepository.deleteById(managedTeam.getId());
        }
        for (UserEntity user : new UserEntity[]{adminUser, managerUser, teamEmployee, outsiderEmployee}) {
            if (user != null && user.getId() != null) {
                userRepository.deleteById(user.getId());
            }
        }
    }

    private UserEntity saveUser(String name, String email, RoleEntity role) {
        UserEntity user = new UserEntity();
        user.setFullName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(TEST_PASSWORD));
        user.setRole(role);
        user.setActive(true);
        user.setTokenVersion(0);
        user.setThemePreference(ThemePreference.LIGHT);
        return userRepository.save(user);
    }

    private String loginAndGetAccessToken(UserEntity user) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(user.getEmail(), TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = OBJECT_MAPPER.readTree(result.getResponse().getContentAsString());
        return node.get("accessToken").asString();
    }

    private static void assertVaryContains(MvcResult result, String... expectedTokens) {
        List<String> actualTokens = result.getResponse().getHeaders(HttpHeaders.VARY).stream()
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        assertThat(actualTokens)
                .as("Expected Vary header to include %s but got %s", Arrays.toString(expectedTokens), actualTokens)
                .contains(expectedTokens);
    }

    private static byte[] createImageBytes(int width, int height, String format) throws IOException {
        BufferedImage img = new BufferedImage(width, height,
                "png".equals(format) ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(new Color(79, 70, 229));
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        assertThat(ImageIO.write(img, format, baos)).isTrue();
        return baos.toByteArray();
    }

    @Test
    void avatarUploadReplaceRetrieveAndDeleteFlowWorksAndUpdatesDtos() throws Exception {
        String empToken = loginAndGetAccessToken(teamEmployee);
        String adminToken = loginAndGetAccessToken(adminUser);
        String managerToken = loginAndGetAccessToken(managerUser);

        // 1. Upload JPEG
        MockMultipartFile jpegFile = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", createImageBytes(300, 300, "jpeg")
        );
        MvcResult uploadJpeg = mockMvc.perform(multipart("/api/profile/avatar")
                        .file(jpegFile)
                        .param("userId", String.valueOf(outsiderEmployee.getId())) // must be ignored
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(teamEmployee.getId()))
                .andExpect(jsonPath("$.avatarUrl").isString())
                .andReturn();
        String firstAvatarUrl = OBJECT_MAPPER.readTree(uploadJpeg.getResponse().getContentAsString())
                .get("avatarUrl").asString();
        assertThat(firstAvatarUrl).startsWith("/api/profile/avatar/" + teamEmployee.getId() + "?v=");
        assertThat(userRepository.findById(outsiderEmployee.getId()).orElseThrow().getAvatarKey()).isNull();
        assertThat(userAvatarRepository.existsById(teamEmployee.getId())).isTrue();

        // 2. Replace with PNG — avatarUrl rotates
        MockMultipartFile pngFile = new MockMultipartFile(
                "file", "avatar.png", "image/png", createImageBytes(200, 200, "png")
        );
        MvcResult uploadPng = mockMvc.perform(multipart("/api/profile/avatar")
                        .file(pngFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").isString())
                .andReturn();
        String secondAvatarUrl = OBJECT_MAPPER.readTree(uploadPng.getResponse().getContentAsString())
                .get("avatarUrl").asString();
        assertThat(secondAvatarUrl).isNotEqualTo(firstAvatarUrl);

        // 3. Authenticated retrieval returns PNG with security & private cache headers + ETag/304
        MvcResult download = mockMvc.perform(get("/api/profile/avatar/" + teamEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.IMAGE_PNG_VALUE))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=300, private"))
                .andReturn();
        assertVaryContains(download, "Origin", "Authorization");
        String eTag = download.getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(eTag).isNotBlank();
        assertThat(download.getResponse().getContentAsByteArray()).isNotEmpty();

        MvcResult notModified = mockMvc.perform(get("/api/profile/avatar/" + teamEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .header(HttpHeaders.IF_NONE_MATCH, eTag))
                .andExpect(status().isNotModified())
                .andReturn();
        assertVaryContains(notModified, "Origin", "Authorization");

        // 4. Existing DTOs carry the updated avatarUrl without exposing binary bytes
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(secondAvatarUrl));

        mockMvc.perform(get("/api/admin/users/" + teamEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(secondAvatarUrl));

        mockMvc.perform(get("/api/teams/" + managedTeam.getId() + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].avatarUrl").value(secondAvatarUrl));

        mockMvc.perform(get("/api/tasks/" + assignedTask.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedToAvatarUrl").value(secondAvatarUrl));

        // 5. Delete avatar clears reference and removes blob; repeated DELETE is safe
        mockMvc.perform(delete("/api/profile/avatar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").doesNotExist());
        assertThat(userAvatarRepository.existsById(teamEmployee.getId())).isFalse();

        mockMvc.perform(delete("/api/profile/avatar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").doesNotExist());

        // 6. GET after deletion returns 404
        mockMvc.perform(get("/api/profile/avatar/" + teamEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidAndOversizedUploadsAreRejectedSafely() throws Exception {
        String empToken = loginAndGetAccessToken(teamEmployee);

        MockMultipartFile svg = new MockMultipartFile(
                "file", "bad.png", "image/png",
                "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/profile/avatar")
                        .file(svg)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only JPEG and PNG avatar images are supported."));

        byte[] oversized = new byte[AvatarImageService.MAX_UPLOAD_BYTES + 1024];
        MockMultipartFile tooBig = new MockMultipartFile("file", "huge.jpg", "image/jpeg", oversized);
        mockMvc.perform(multipart("/api/profile/avatar")
                        .file(tooBig)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isContentTooLarge());
    }

    @Test
    void avatarRetrievalEnforcesExistingUserVisibilityRules() throws Exception {
        String adminToken = loginAndGetAccessToken(adminUser);
        String managerToken = loginAndGetAccessToken(managerUser);
        String teamEmpToken = loginAndGetAccessToken(teamEmployee);
        String outsiderToken = loginAndGetAccessToken(outsiderEmployee);

        // Give all users valid avatars
        byte[] png = createImageBytes(120, 120, "png");
        for (String token : new String[]{adminToken, managerToken, teamEmpToken, outsiderToken}) {
            mockMvc.perform(multipart("/api/profile/avatar")
                            .file(new MockMultipartFile("file", "a.png", "image/png", png))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk());
        }

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/profile/avatar/" + teamEmployee.getId()))
                .andExpect(status().isUnauthorized());

        // Self -> 200
        mockMvc.perform(get("/api/profile/avatar/" + outsiderEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isOk());

        // Admin -> 200 for any user; 404 for nonexistent user
        mockMvc.perform(get("/api/profile/avatar/" + outsiderEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/profile/avatar/99999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // Manager -> 200 for team member, 403 for unrelated outsider and nonexistent ID (anti-enumeration)
        mockMvc.perform(get("/api/profile/avatar/" + teamEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/profile/avatar/" + outsiderEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/profile/avatar/99999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isForbidden());

        // Employee -> 200 for creator of their assigned task (managerUser), 403 for outsider, admin, and nonexistent ID
        mockMvc.perform(get("/api/profile/avatar/" + managerUser.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + teamEmpToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/profile/avatar/" + outsiderEmployee.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + teamEmpToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/profile/avatar/" + adminUser.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + teamEmpToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/profile/avatar/99999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + teamEmpToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void themePreferenceValidatesPersistsAndScopesToAuthenticatedUser() throws Exception {
        String empToken = loginAndGetAccessToken(teamEmployee);

        // Unauthenticated -> 401
        mockMvc.perform(patch("/api/profile/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"themePreference":"DARK"}
                                """))
                .andExpect(status().isUnauthorized());

        // Update DARK, SYSTEM, LIGHT (ignoring any client-supplied userId)
        for (String theme : new String[]{"DARK", "SYSTEM", "LIGHT"}) {
            mockMvc.perform(patch("/api/profile/preferences")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"themePreference":"%s","userId":%d}
                                    """.formatted(theme, outsiderEmployee.getId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(teamEmployee.getId()))
                    .andExpect(jsonPath("$.themePreference").value(theme));

            mockMvc.perform(get("/api/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.themePreference").value(theme));
        }

        // Outsider preference remains untouched
        assertThat(userRepository.findById(outsiderEmployee.getId()).orElseThrow().getThemePreference())
                .isEqualTo(ThemePreference.LIGHT);

        // Invalid enum -> 400
        mockMvc.perform(patch("/api/profile/preferences")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"themePreference":"NEON"}
                                """))
                .andExpect(status().isBadRequest());

        // Missing value -> 400
        mockMvc.perform(patch("/api/profile/preferences")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void avatarPresetSelectionPersistsAndIsPreservedAcrossPhotoUploadAndDelete() throws Exception {
        String empToken = loginAndGetAccessToken(teamEmployee);
        String adminToken = loginAndGetAccessToken(adminUser);
        String managerToken = loginAndGetAccessToken(managerUser);

        AvatarPreset initialOutsiderPreset = userRepository.findById(outsiderEmployee.getId()).orElseThrow().getAvatarPreset();
        assertThat(initialOutsiderPreset).isNotNull();

        // Unauthenticated -> 401
        mockMvc.perform(patch("/api/profile/avatar/preset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avatarPreset":"BOY_2"}
                                """))
                .andExpect(status().isUnauthorized());

        // Valid preset update (ignoring client-supplied userId)
        mockMvc.perform(patch("/api/profile/avatar/preset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avatarPreset":"BOY_2","userId":%d}
                                """.formatted(outsiderEmployee.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(teamEmployee.getId()))
                .andExpect(jsonPath("$.avatarPreset").value("BOY_2"));

        // Outsider preset remains untouched
        assertThat(userRepository.findById(outsiderEmployee.getId()).orElseThrow().getAvatarPreset())
                .isEqualTo(initialOutsiderPreset);

        // Persists across /api/auth/me and propagates to Admin, Team, and Task DTOs
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarPreset").value("BOY_2"));
        mockMvc.perform(get("/api/admin/users/" + teamEmployee.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarPreset").value("BOY_2"));
        mockMvc.perform(get("/api/teams/" + managedTeam.getId() + "/members").header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].avatarPreset").value("BOY_2"));
        mockMvc.perform(get("/api/tasks/" + assignedTask.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedToAvatarPreset").value("BOY_2"));

        // Invalid & missing preset -> 400
        mockMvc.perform(patch("/api/profile/avatar/preset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avatarPreset":"ALIEN"}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/profile/avatar/preset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Uploading a personal photo sets avatarUrl while preserving avatarPreset
        MockMultipartFile pngFile = new MockMultipartFile(
                "file", "avatar.png", "image/png", createImageBytes(160, 160, "png")
        );
        mockMvc.perform(multipart("/api/profile/avatar")
                        .file(pngFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").isString())
                .andExpect(jsonPath("$.avatarPreset").value("BOY_2"));

        // Removing the uploaded photo clears avatarUrl while preserving avatarPreset
        mockMvc.perform(delete("/api/profile/avatar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").doesNotExist())
                .andExpect(jsonPath("$.avatarPreset").value("BOY_2"));
    }
}
