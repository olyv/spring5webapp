package com.example.configuration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 🧩 User-level @Configuration:
 * Evaluated BEFORE @AutoConfiguration classes.
 * Beans defined here can both trigger @ConditionalOnBean in auto-configurations
 * and override @ConditionalOnMissingBean defaults in auto-configurations.
 */
@Configuration
public class UserAppConfiguration {

    /**
     * ✅ Registers a user-owned feature bean consumed later by GreetingAutoConfiguration.
     */
    @Bean
    @ConditionalOnProperty(name = "demo.user-feature.enabled", havingValue = "true", matchIfMissing = true)
    public UserFeatureFlag userFeatureFlag() {
        return new UserFeatureFlag("enabled-by-user-config");
    }

    /**
     * 🔄 When enabled, this user-defined GreetingService is registered before GreetingAutoConfiguration
     * runs, causing the auto-configuration's @ConditionalOnMissingBean(GreetingService.class) to back off.
     */
    @Bean
    @ConditionalOnProperty(name = "demo.custom-greeting.enabled", havingValue = "true", matchIfMissing = false)
    public GreetingService customGreetingService() {
        return () -> "user-custom-greeting";
    }

    public record UserFeatureFlag(String state) {}
}
