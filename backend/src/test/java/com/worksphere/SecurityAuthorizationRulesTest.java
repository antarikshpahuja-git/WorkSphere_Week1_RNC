package com.worksphere;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAuthorizationRulesTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedRequestsReturn401AcrossResourceEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/teams")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/tasks/1/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshCookieAloneDoesNotAuthenticateResourceEndpoints() throws Exception {
        Cookie refreshCookie = new Cookie("worksphere_refresh", "some-opaque-token");
        mockMvc.perform(get("/api/tasks").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void csrfRemainsEnforcedOnRefreshAndLogoutEndpoints() throws Exception {
        mockMvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid or missing CSRF token."));
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid or missing CSRF token."));
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeIsDeniedAdminTeamsAndWriteEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/projects")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/tasks")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/tasks/1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void managerIsDeniedAdminAndTeamWriteEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams/1/members")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/teams/1/members/2")).andExpect(status().isForbidden());
    }
}
