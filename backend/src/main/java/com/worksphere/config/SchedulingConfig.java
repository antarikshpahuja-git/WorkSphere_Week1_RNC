package com.worksphere.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables scheduled background jobs outside the database-free test profile.
 */
@Configuration
@EnableScheduling
@Profile("!test")
@ConditionalOnProperty(
        name = "app.security.refresh-token.cleanup.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class SchedulingConfig {
}
