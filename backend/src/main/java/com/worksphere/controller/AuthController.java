package com.worksphere.controller;

import com.worksphere.dto.AuthResponse;
import com.worksphere.dto.ForgotPasswordRequest;
import com.worksphere.dto.LoginRequest;
import com.worksphere.dto.ResetPasswordRequest;
import com.worksphere.dto.UserProfileResponse;
import com.worksphere.dto.ValidateResetTokenRequest;
import com.worksphere.security.AuthenticatedUser;
import com.worksphere.service.AuthService;
import com.worksphere.service.PasswordResetService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Profile("!test")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final String refreshCookieName;
    private final boolean cookieSecure;
    private final String cookieSameSite;

    public AuthController(
            AuthService authService,
            PasswordResetService passwordResetService,
            @Value("${app.cookie.refresh-name:worksphere_refresh}") String refreshCookieName,
            @Value("${app.cookie.secure:true}") boolean cookieSecure,
            @Value("${app.cookie.same-site:Lax}") String cookieSameSite
    ) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.refreshCookieName = refreshCookieName;
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = cookieSameSite;
    }

    /**
     * Triggers Spring Security to emit the XSRF-TOKEN cookie so clients can send X-XSRF-TOKEN
     * on cookie-authenticated endpoints (/api/auth/refresh and /api/auth/logout).
     */
    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok(Map.of(
                "headerName", csrfToken.getHeaderName(),
                "parameterName", csrfToken.getParameterName()
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthService.IssuedSession session = authService.login(request);
        ResponseCookie cookie = buildRefreshCookie(
                session.rawRefreshToken(),
                Duration.ofSeconds(authService.getRefreshTokenTtlSeconds())
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(session.authResponse());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request, HttpServletResponse response) {
        String rawRefreshToken = extractRefreshCookie(request);
        try {
            AuthService.IssuedSession session = authService.refresh(rawRefreshToken);
            ResponseCookie cookie = buildRefreshCookie(
                    session.rawRefreshToken(),
                    Duration.ofSeconds(authService.getRefreshTokenTtlSeconds())
            );
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, cookie.toString())
                    .body(session.authResponse());
        } catch (RuntimeException ex) {
            // Clear invalid or reused refresh cookie from the client immediately
            ResponseCookie cleared = buildRefreshCookie("", Duration.ZERO);
            response.addHeader(HttpHeaders.SET_COOKIE, cleared.toString());
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            HttpServletRequest request,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser
    ) {
        String rawRefreshToken = extractRefreshCookie(request);
        authService.logout(rawRefreshToken, authenticatedUser);
        ResponseCookie cleared = buildRefreshCookie("", Duration.ZERO);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> me(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(authService.getCurrentUserProfile(authenticatedUser.getId()));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request
    ) {
        String message = passwordResetService.requestPasswordReset(request.email());
        return ResponseEntity.ok(Map.of("message", message));
    }

    @PostMapping("/reset-password/validate")
    public ResponseEntity<Map<String, Boolean>> validateResetToken(
            @Valid @RequestBody ValidateResetTokenRequest request
    ) {
        passwordResetService.validateResetToken(request.token());
        return ResponseEntity.ok(Map.of("valid", true));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        passwordResetService.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.ok(Map.of(
                "message", "Your password has been reset successfully. You can now sign in with your new password."
        ));
    }

    private ResponseCookie buildRefreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(refreshCookieName, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/api/auth")
                .maxAge(maxAge)
                .build();
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (refreshCookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
