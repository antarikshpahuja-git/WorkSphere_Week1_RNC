package com.worksphere.config;

import com.worksphere.entity.AvatarPreset;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Controlled one-time initial ADMIN provisioning via environment variables.
 * - Never creates hardcoded default credentials.
 * - Never overwrites an existing ADMIN account or password.
 * - Never logs passwords or password hashes.
 * - Fails safely when bootstrap env vars are partially provided or too weak.
 */
@Component
@Profile("!test")
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);
    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminName;

    public AdminBootstrapRunner(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap-admin.email:}") String adminEmail,
            @Value("${app.bootstrap-admin.password:}") String adminPassword,
            @Value("${app.bootstrap-admin.name:WorkSphere Administrator}") String adminName
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail == null ? "" : adminEmail.trim();
        this.adminPassword = adminPassword == null ? "" : adminPassword;
        this.adminName = (adminName == null || adminName.isBlank())
                ? "WorkSphere Administrator"
                : adminName.trim();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        long existingAdmins = userRepository.countByRole_Name(RoleName.ADMIN);
        if (existingAdmins > 0) {
            log.info("ADMIN account already provisioned; bootstrap runner skipped without modifying existing accounts.");
            return;
        }

        boolean hasEmail = !adminEmail.isEmpty();
        boolean hasPassword = !adminPassword.isEmpty();

        if (!hasEmail && !hasPassword) {
            log.warn("No ADMIN account exists and APP_BOOTSTRAP_ADMIN_EMAIL / APP_BOOTSTRAP_ADMIN_PASSWORD are not set. " +
                    "Set both environment variables locally to provision the initial administrator.");
            return;
        }

        if (!hasEmail || !hasPassword) {
            throw new IllegalStateException(
                    "Incomplete bootstrap configuration: both APP_BOOTSTRAP_ADMIN_EMAIL and APP_BOOTSTRAP_ADMIN_PASSWORD must be provided."
            );
        }

        String normalizedEmail = adminEmail.toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
            throw new IllegalStateException("APP_BOOTSTRAP_ADMIN_EMAIL is not a valid email address.");
        }

        if (adminPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "APP_BOOTSTRAP_ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters long."
            );
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalStateException(
                    "Cannot bootstrap ADMIN: an account with APP_BOOTSTRAP_ADMIN_EMAIL already exists."
            );
        }

        RoleEntity adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseThrow(() -> new IllegalStateException("ADMIN role missing from database. Ensure Flyway migrations ran."));

        UserEntity admin = new UserEntity();
        admin.setFullName(adminName);
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(adminRole);
        admin.setJobTitle("Platform Administrator");
        admin.setActive(true);
        admin.setTokenVersion(0);

        UserEntity saved = userRepository.save(admin);
        if (saved != null && saved.getId() != null) {
            saved.setAvatarPreset(AvatarPreset.defaultForUserId(saved.getId()));
        }
        log.info("Initial ADMIN account provisioned for {}. Unset APP_BOOTSTRAP_ADMIN_PASSWORD before subsequent restarts.",
                maskEmail(normalizedEmail));
    }

    private static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? email.substring(at) : "");
        return email.charAt(0) + "***" + email.substring(at);
    }
}
