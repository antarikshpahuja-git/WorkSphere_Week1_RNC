package com.worksphere.service;

import com.worksphere.dto.UserProfileResponse;
import com.worksphere.entity.AvatarPreset;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.ThemePreference;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.repository.TaskJpaRepository;
import com.worksphere.repository.TeamRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.UUID;

/**
 * Self-service profile personalization APIs (avatar management & theme preference)
 * plus object-level-authorized avatar retrieval.
 *
 * Design notes:
 * - Avatar image decoding/re-encoding executes OUTSIDE database transactions so Hikari
 *   connections are never held during CPU-bound ImageIO work.
 * - Avatar bytes stay decoupled in user_avatars; ordinary user queries only see UUID avatarKey.
 * - Authorization is checked BEFORE checking avatar existence to prevent user enumeration.
 */
@Service
@Profile("!test")
public class UserProfileService {

    private static final Logger log = LoggerFactory.getLogger(UserProfileService.class);

    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final TaskJpaRepository taskJpaRepository;
    private final AvatarImageService avatarImageService;
    private final AvatarStorageService avatarStorageService;
    private final TransactionOperations writeTx;
    private final TransactionOperations readTx;

    @Autowired
    public UserProfileService(
            UserRepository userRepository,
            TeamRepository teamRepository,
            TaskJpaRepository taskJpaRepository,
            AvatarImageService avatarImageService,
            AvatarStorageService avatarStorageService,
            PlatformTransactionManager transactionManager
    ) {
        this(
                userRepository,
                teamRepository,
                taskJpaRepository,
                avatarImageService,
                avatarStorageService,
                new TransactionTemplate(transactionManager),
                createReadOnlyTemplate(transactionManager)
        );
    }

    UserProfileService(
            UserRepository userRepository,
            TeamRepository teamRepository,
            TaskJpaRepository taskJpaRepository,
            AvatarImageService avatarImageService,
            AvatarStorageService avatarStorageService,
            TransactionOperations writeTx,
            TransactionOperations readTx
    ) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.teamRepository = Objects.requireNonNull(teamRepository, "teamRepository must not be null");
        this.taskJpaRepository = Objects.requireNonNull(taskJpaRepository, "taskJpaRepository must not be null");
        this.avatarImageService = Objects.requireNonNull(avatarImageService, "avatarImageService must not be null");
        this.avatarStorageService = Objects.requireNonNull(avatarStorageService, "avatarStorageService must not be null");
        this.writeTx = Objects.requireNonNull(writeTx, "writeTx must not be null");
        this.readTx = Objects.requireNonNull(readTx, "readTx must not be null");
    }

    private static TransactionTemplate createReadOnlyTemplate(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        return template;
    }

    public UserProfileResponse uploadAvatar(AuthenticatedUser currentUser, byte[] rawBytes) {
        Long userId = requireAuthenticatedUserId(currentUser);
        // Decode, validate, resize, and re-encode BEFORE opening a DB transaction
        AvatarImageService.ProcessedAvatar processed = avatarImageService.process(rawBytes);

        UserProfileResponse response = writeTx.execute(status -> {
            UserEntity user = loadActiveUserForUpdate(userId);
            avatarStorageService.store(user.getId(), processed.contentType(), processed.data());
            user.setAvatarKey(UUID.randomUUID());
            UserEntity saved = userRepository.save(user);
            return UserProfileResponse.from(saved);
        });

        log.info("Updated avatar for userId={} ({}, {} bytes).",
                userId, processed.contentType(), processed.data().length);
        return response;
    }

    public UserProfileResponse deleteAvatar(AuthenticatedUser currentUser) {
        Long userId = requireAuthenticatedUserId(currentUser);

        UserProfileResponse response = writeTx.execute(status -> {
            UserEntity user = loadActiveUserForUpdate(userId);
            avatarStorageService.deleteByUserId(user.getId());
            if (user.getAvatarKey() != null) {
                user.setAvatarKey(null);
                user = userRepository.save(user);
            }
            return UserProfileResponse.from(user);
        });

        log.info("Removed avatar for userId={}.", userId);
        return response;
    }

    public UserProfileResponse updateAvatarPreset(AuthenticatedUser currentUser, AvatarPreset avatarPreset) {
        Long userId = requireAuthenticatedUserId(currentUser);
        if (avatarPreset == null) {
            throw new BadRequestException("Avatar preset is required (GIRL_1, GIRL_2, BOY_1, BOY_2, BOY_3, or BOY_4).");
        }

        // Only updates avatar_preset; uploaded avatar_key and user_avatars remain untouched.
        return writeTx.execute(status -> {
            UserEntity user = loadActiveUserForUpdate(userId);
            user.setAvatarPreset(avatarPreset);
            UserEntity saved = userRepository.save(user);
            return UserProfileResponse.from(saved);
        });
    }

    public UserProfileResponse updateThemePreference(AuthenticatedUser currentUser, ThemePreference themePreference) {
        Long userId = requireAuthenticatedUserId(currentUser);
        if (themePreference == null) {
            throw new BadRequestException("Theme preference is required (LIGHT, DARK, or SYSTEM).");
        }

        return writeTx.execute(status -> {
            UserEntity user = loadActiveUserForUpdate(userId);
            user.setThemePreference(themePreference);
            UserEntity saved = userRepository.save(user);
            return UserProfileResponse.from(saved);
        });
    }

    public AvatarDownload getAvatar(Long targetUserId, AuthenticatedUser currentUser) {
        requireAuthenticatedUserId(currentUser);
        if (targetUserId == null || targetUserId <= 0) {
            throw new BadRequestException("Invalid user ID.");
        }

        return readTx.execute(status -> {
            // Check authorization BEFORE checking whether the user/avatar exists (prevents enumeration)
            assertCanViewAvatar(targetUserId, currentUser);

            UserEntity target = userRepository.findById(targetUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Avatar not found."));
            UUID avatarKey = target.getAvatarKey();
            if (avatarKey == null) {
                throw new ResourceNotFoundException("Avatar not found.");
            }

            AvatarStorageService.StoredAvatar stored = avatarStorageService.findByUserId(targetUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Avatar not found."));
            return new AvatarDownload(stored.contentType(), stored.data(), avatarKey);
        });
    }

    private void assertCanViewAvatar(Long targetUserId, AuthenticatedUser currentUser) {
        if (currentUser.getId().equals(targetUserId)) {
            return;
        }
        RoleName role = currentUser.getRole();
        if (role == RoleName.ADMIN) {
            return;
        }
        if (role == RoleName.MANAGER) {
            boolean inManagedTeam = teamRepository.existsManagedTeamWithMember(currentUser.getId(), targetUserId);
            boolean inManagedTask = !inManagedTeam
                    && taskJpaRepository.existsTaskInManagedTeamInvolvingUser(currentUser.getId(), targetUserId);
            if (inManagedTeam || inManagedTask) {
                return;
            }
            throw new AccessDeniedException("You do not have permission to view this avatar.");
        }
        if (role == RoleName.EMPLOYEE) {
            if (taskJpaRepository.existsAssignedTaskCreatedByUser(currentUser.getId(), targetUserId)) {
                return;
            }
            throw new AccessDeniedException("You do not have permission to view this avatar.");
        }
        throw new AccessDeniedException("You do not have permission to view this avatar.");
    }

    private UserEntity loadActiveUserForUpdate(Long userId) {
        UserEntity user = userRepository.findByIdForUpdate(userId)
                .filter(UserEntity::isActive)
                .orElseThrow(() -> new BadCredentialsException("Authentication required."));
        return user;
    }

    private static Long requireAuthenticatedUserId(AuthenticatedUser currentUser) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new BadCredentialsException("Authentication required.");
        }
        return currentUser.getId();
    }

    public record AvatarDownload(String contentType, byte[] data, UUID avatarKey) {
    }
}
