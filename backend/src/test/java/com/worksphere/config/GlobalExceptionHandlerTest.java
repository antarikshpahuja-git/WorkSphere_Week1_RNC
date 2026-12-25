package com.worksphere.config;

import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ConflictException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.model.ApiError;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static MockHttpServletRequest request(String path) {
        return new MockHttpServletRequest("GET", path);
    }

    @Test
    void accessDeniedReturns403Json() {
        ResponseEntity<ApiError> response = handler.handleAccessDenied(
                new AccessDeniedException("denied"), request("/api/admin/users")
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(403);
        assertThat(response.getBody().path()).isEqualTo("/api/admin/users");
        assertThat(response.getBody().message()).isEqualTo("You do not have permission to access this resource.");
    }

    @Test
    void resourceNotFoundReturns404Json() {
        ResponseEntity<ApiError> response = handler.handleNotFound(
                new ResourceNotFoundException("Project not found."), request("/api/projects/99")
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().message()).isEqualTo("Project not found.");
    }

    @Test
    void conflictReturns409Json() {
        ResponseEntity<ApiError> response = handler.handleConflict(
                new ConflictException("Email already exists."), request("/api/admin/users")
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
        assertThat(response.getBody().message()).isEqualTo("Email already exists.");
    }

    @Test
    void badRequestReturns400Json() {
        ResponseEntity<ApiError> response = handler.handleBadRequest(
                new BadRequestException("Assignee is not an active member of this team."), request("/api/tasks")
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().message()).isEqualTo("Assignee is not an active member of this team.");
    }
}
