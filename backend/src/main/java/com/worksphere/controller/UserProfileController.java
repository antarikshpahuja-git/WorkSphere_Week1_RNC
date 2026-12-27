package com.worksphere.controller;

import com.worksphere.dto.UpdateAvatarPresetRequest;
import com.worksphere.dto.UpdateThemePreferenceRequest;
import com.worksphere.dto.UserProfileResponse;
import com.worksphere.exception.BadRequestException;
import com.worksphere.security.AuthenticatedUser;
import com.worksphere.service.AvatarImageService;
import com.worksphere.service.UserProfileService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;

/**
 * Authenticated profile personalization endpoints (avatars & theme preference).
 * All self-service mutations derive the user ID strictly from @AuthenticationPrincipal.
 */
@RestController
@RequestMapping("/api/profile")
@Profile("!test")
public class UserProfileController {

    private final UserProfileService userProfileService;

    public UserProfileController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UserProfileResponse> uploadAvatar(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam("file") MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please upload a non-empty JPEG or PNG image.");
        }
        if (file.getSize() > AvatarImageService.MAX_UPLOAD_BYTES) {
            throw new MaxUploadSizeExceededException(AvatarImageService.MAX_UPLOAD_BYTES);
        }

        byte[] rawBytes;
        try {
            rawBytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read uploaded image file.");
        }

        UserProfileResponse updated = userProfileService.uploadAvatar(authenticatedUser, rawBytes);
        return ResponseEntity.ok(updated);
    }

    @PatchMapping("/avatar/preset")
    public ResponseEntity<UserProfileResponse> updateAvatarPreset(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody UpdateAvatarPresetRequest request
    ) {
        UserProfileResponse updated = userProfileService.updateAvatarPreset(
                authenticatedUser,
                request.avatarPreset()
        );
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/avatar")
    public ResponseEntity<UserProfileResponse> deleteAvatar(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser
    ) {
        UserProfileResponse updated = userProfileService.deleteAvatar(authenticatedUser);
        return ResponseEntity.ok(updated);
    }

    @GetMapping("/avatar/{userId}")
    public ResponseEntity<byte[]> getAvatar(
            @PathVariable Long userId,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            HttpServletResponse response
    ) {
        UserProfileService.AvatarDownload avatar = userProfileService.getAvatar(userId, authenticatedUser);
        String eTag = "\"" + avatar.avatarKey() + "\"";
        appendVaryHeader(response, HttpHeaders.AUTHORIZATION);

        if (ifNoneMatch != null && ifNoneMatch.equals(eTag)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate())
                    .eTag(eTag)
                    .header("X-Content-Type-Options", "nosniff")
                    .build();
        }

        String safeFilename = AvatarImageService.CONTENT_TYPE_PNG.equals(avatar.contentType())
                ? "avatar.png"
                : "avatar.jpg";

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(avatar.contentType()))
                .contentLength(avatar.data().length)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate())
                .eTag(eTag)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + safeFilename + "\"")
                .body(avatar.data());
    }

    /**
     * Merges a required token into the existing Vary header without overwriting values
     * already added by Spring Security's CorsFilter (such as Origin).
     */
    private static void appendVaryHeader(HttpServletResponse response, String requiredValue) {
        Collection<String> existingValues = response.getHeaders(HttpHeaders.VARY);
        LinkedHashMap<String, String> tokens = new LinkedHashMap<>();
        if (existingValues != null) {
            for (String headerLine : existingValues) {
                if (headerLine == null) {
                    continue;
                }
                for (String rawToken : headerLine.split(",")) {
                    String token = rawToken.trim();
                    if (!token.isEmpty()) {
                        tokens.putIfAbsent(token.toLowerCase(Locale.ROOT), token);
                    }
                }
            }
        }
        tokens.putIfAbsent(requiredValue.toLowerCase(Locale.ROOT), requiredValue);
        response.setHeader(HttpHeaders.VARY, String.join(", ", tokens.values()));
    }

    @PatchMapping("/preferences")
    public ResponseEntity<UserProfileResponse> updatePreferences(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody UpdateThemePreferenceRequest request
    ) {
        UserProfileResponse updated = userProfileService.updateThemePreference(
                authenticatedUser,
                request.themePreference()
        );
        return ResponseEntity.ok(updated);
    }
}
