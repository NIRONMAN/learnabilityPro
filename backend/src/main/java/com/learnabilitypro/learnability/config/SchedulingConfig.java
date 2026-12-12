package com.learnabilitypro.learnability.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring's scheduled task execution when the database keep-alive service is active.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "application.db-keepalive.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class SchedulingConfig {
}
