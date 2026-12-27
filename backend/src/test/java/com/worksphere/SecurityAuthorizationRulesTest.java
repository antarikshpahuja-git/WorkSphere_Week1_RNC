package com.worksphere;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
        mockMvc.perform(post("/api/profile/avatar")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/profile/avatar/preset")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/profile/avatar")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/profile/avatar/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/profile/preferences")).andExpect(status().isUnauthorized());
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
    void csrfAcceptsMatchingRawCookieAndHeaderAndRejectsMismatch() throws Exception {
        Cookie xsrfCookie = new Cookie("XSRF-TOKEN", "raw-spa-csrf-token-value");
        Cookie mismatchedCookie = new Cookie("XSRF-TOKEN", "different-csrf-token-value");

        // Matching raw XSRF-TOKEN cookie and X-XSRF-TOKEN header must pass CSRF validation
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(403));

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(403));

        // Mismatched cookie and header must still be rejected with 403
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(mismatchedCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid or missing CSRF token."));

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(mismatchedCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid or missing CSRF token."));
    }

    @Test
    void profileMutationEndpointsRejectRefreshCookieAloneWithoutCsrfError() throws Exception {
        Cookie refreshCookie = new Cookie("worksphere_refresh", "some-opaque-token");

        mockMvc.perform(patch("/api/profile/avatar/preset").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/profile/preferences").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/profile/avatar").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/profile/avatar").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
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

    @Test
    void actuatorHealthAndProbesArePublicWithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void securityHeadersAreAppliedToResponses() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("img-src 'self' data: blob:;")))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy",
                        "camera=(), microphone=(), geolocation=(), payment=(), usb=()"));
    }

    @Test
    void nonHealthActuatorEndpointsAreNotPublic() throws Exception {
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health/unknown"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void forgotAndResetPasswordEndpointsBypassAuthAndCsrf() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password"))
                .andExpect(result -> {
                    int code = result.getResponse().getStatus();
                    org.assertj.core.api.Assertions.assertThat(code).isNotIn(401, 403);
                });
        mockMvc.perform(post("/api/auth/reset-password/validate"))
                .andExpect(result -> {
                    int code = result.getResponse().getStatus();
                    org.assertj.core.api.Assertions.assertThat(code).isNotIn(401, 403);
                });
        mockMvc.perform(post("/api/auth/reset-password"))
                .andExpect(result -> {
                    int code = result.getResponse().getStatus();
                    org.assertj.core.api.Assertions.assertThat(code).isNotIn(401, 403);
                });
        mockMvc.perform(get("/api/auth/reset-password/validate"))
                .andExpect(status().isUnauthorized());
    }
}
