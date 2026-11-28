package com.example.configuration;

import com.example.configuration.UserAppConfiguration.UserFeatureFlag;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * ⚙️ @AutoConfiguration:
 * Loaded via META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
 * (and excluded from @ComponentScan by Spring Boot's AutoConfigurationExcludeFilter),
 * so it is evaluated AFTER user @Configuration classes like UserAppConfiguration.
 */
@AutoConfiguration
public class GreetingAutoConfiguration {

    /**
     * 🔄 @ConditionalOnMissingBean(GreetingService.class):
     * Provides a default GreetingService only if no user @Configuration registered one first.
     */
    @Bean
    @ConditionalOnMissingBean(GreetingService.class)
    public GreetingService defaultGreetingService() {
        return () -> "auto-configured-greeting";
    }

    /**
     * ✅ @ConditionalOnBean(UserFeatureFlag.class):
     * Safely reacts to a bean defined in user @Configuration because @AutoConfiguration
     * is evaluated after user configuration classes.
     */
    @Bean
    @ConditionalOnBean(UserFeatureFlag.class)
    public FeatureSummary featureSummary(UserFeatureFlag flag) {
        return new FeatureSummary(flag.state());
    }

    public record FeatureSummary(String flagState) {}
}
