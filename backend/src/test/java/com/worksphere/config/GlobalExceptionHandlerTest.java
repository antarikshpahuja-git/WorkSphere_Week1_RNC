package com.worksphere.config;

import com.worksphere.exception.AvatarProcessingBusyException;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ConflictException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.model.ApiError;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.List;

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

    @Test
    void methodArgumentTypeMismatchReturns400Json() {
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", Long.class, "id", null, new NumberFormatException("For input string: \"abc\"")
        );
        ResponseEntity<ApiError> response = handler.handleTypeMismatch(ex, request("/api/tasks/abc"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().message()).isEqualTo("Invalid value supplied for parameter 'id'.");
    }

    @Test
    void methodNotSupportedReturns405WithAllowHeader() {
        HttpRequestMethodNotSupportedException ex =
                new HttpRequestMethodNotSupportedException("DELETE", List.of("GET", "POST"));
        ResponseEntity<ApiError> response = handler.handleMethodNotSupported(ex, request("/api/projects"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(response.getHeaders().getFirst(HttpHeaders.ALLOW)).isEqualTo("GET, POST");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(405);
        assertThat(response.getBody().message()).contains("DELETE");
    }

    @Test
    void dataIntegrityViolationReturns409WithoutLeakingSqlDetails() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException(
                "ERROR: duplicate key value violates unique constraint \"users_email_key\""
        );
        ResponseEntity<ApiError> response = handler.handleDataIntegrityViolation(ex, request("/api/admin/users"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
        assertThat(response.getBody().message()).doesNotContain("users_email_key").doesNotContain("duplicate key");
    }

    @Test
    void maxUploadSizeExceededReturns413Json() {
        ResponseEntity<ApiError> response = handler.handleMaxUploadSize(
                new MaxUploadSizeExceededException(2 * 1024 * 1024L), request("/api/profile/avatar")
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(413);
        assertThat(response.getBody().message()).contains("2 MB");
    }

    @Test
    void missingPartAndMultipartExceptionReturn400WithoutLeakingInternals() {
        ResponseEntity<ApiError> missing = handler.handleMissingPart(
                new MissingServletRequestPartException("file"), request("/api/profile/avatar")
        );
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missing.getBody()).isNotNull();
        assertThat(missing.getBody().message()).contains("file");

        ResponseEntity<ApiError> malformed = handler.handleMultipartError(
                new MultipartException("internal Tomcat FileItemFactory boom"), request("/api/profile/avatar")
        );
        assertThat(malformed.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(malformed.getBody()).isNotNull();
        assertThat(malformed.getBody().message()).doesNotContain("Tomcat").doesNotContain("FileItemFactory");
    }

    @Test
    void avatarProcessingBusyReturns503WithRetryAfter() {
        ResponseEntity<ApiError> response = handler.handleAvatarBusy(
                new AvatarProcessingBusyException("Avatar processing is temporarily busy. Please try again shortly."),
                request("/api/profile/avatar")
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("5");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(503);
    }
}
