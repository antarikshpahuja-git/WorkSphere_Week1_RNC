package com.worksphere.service;

import com.worksphere.dto.AdminUserResponse;
import com.worksphere.dto.CreateUserRequest;
import com.worksphere.entity.AvatarPreset;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.exception.ConflictException;
import com.worksphere.exception.ResourceNotFoundException;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@Profile("!test")
public class AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminUserService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<AdminUserResponse> listUsers() {
        return userRepository.findAllByOrderByIdAsc().stream()
                .map(AdminUserResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getUser(Long id) {
        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        return AdminUserResponse.from(user);
    }

    @Transactional
    public AdminUserResponse createUser(CreateUserRequest request, Long actorAdminId) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists.");
        }

        RoleEntity role = roleRepository.findByName(request.role())
                .orElseThrow(() -> new BadRequestException("Invalid role specified."));

        UserEntity user = new UserEntity();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(role);
        user.setJobTitle(normalizeOptional(request.jobTitle()));
        user.setActive(true);
        user.setTokenVersion(0);

        UserEntity saved = userRepository.save(user);
        saved.setAvatarPreset(AvatarPreset.defaultForUserId(saved.getId()));
        log.info("Admin userId={} created userId={} with role={}", actorAdminId, saved.getId(), role.getName());
        return AdminUserResponse.from(saved);
    }

    @Transactional
    public AdminUserResponse updateRole(Long targetUserId, RoleName nextRole, Long actorAdminId) {
        if (nextRole == null) {
            throw new BadRequestException("Role is required.");
        }

        // Lock active ADMIN rows first in deterministic order to serialize concurrent demotions
        List<UserEntity> activeAdmins = userRepository.findActiveByRoleForUpdate(RoleName.ADMIN);

        UserEntity target = userRepository.findByIdForUpdate(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        RoleName currentRole = target.getRole().getName();
        if (currentRole == nextRole) {
            return AdminUserResponse.from(target);
        }

        if (currentRole == RoleName.ADMIN && target.isActive() && activeAdmins.size() <= 1) {
            throw new BadRequestException("Cannot change the role of the last active ADMIN account.");
        }

        RoleEntity newRoleEntity = roleRepository.findByName(nextRole)
                .orElseThrow(() -> new BadRequestException("Invalid role specified."));

        target.setRole(newRoleEntity);
        target.incrementTokenVersion();
        refreshTokenRepository.revokeAllForUser(target.getId(), Instant.now());

        UserEntity saved = userRepository.save(target);
        log.info("Admin userId={} changed role of userId={} from {} to {} (sessions revoked)",
                actorAdminId, saved.getId(), currentRole, nextRole);
        return AdminUserResponse.from(saved);
    }

    @Transactional
    public AdminUserResponse updateStatus(Long targetUserId, boolean nextActive, Long actorAdminId) {
        if (!nextActive && targetUserId.equals(actorAdminId)) {
            throw new BadRequestException("You cannot deactivate your own account.");
        }

        // Lock active ADMIN rows first in deterministic order to serialize concurrent deactivations
        List<UserEntity> activeAdmins = !nextActive
                ? userRepository.findActiveByRoleForUpdate(RoleName.ADMIN)
                : List.of();

        UserEntity target = userRepository.findByIdForUpdate(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (target.isActive() == nextActive) {
            return AdminUserResponse.from(target);
        }

        if (!nextActive && target.getRole().getName() == RoleName.ADMIN && activeAdmins.size() <= 1) {
            throw new BadRequestException("Cannot deactivate the last active ADMIN account.");
        }

        target.setActive(nextActive);
        if (!nextActive) {
            target.incrementTokenVersion();
            refreshTokenRepository.revokeAllForUser(target.getId(), Instant.now());
        }

        UserEntity saved = userRepository.save(target);
        log.info("Admin userId={} set active={} for userId={}{}",
                actorAdminId, nextActive, saved.getId(), !nextActive ? " (sessions revoked)" : "");
        return AdminUserResponse.from(saved);
    }

    private static String normalizeOptional(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
