package com.example.configuration;

import com.example.configuration.AuditMetricsAutoConfiguration.AuditMetrics;
import com.example.configuration.GreetingAutoConfiguration.FeatureSummary;
import com.example.configuration.StorageBackendAutoConfiguration.StorageBackend;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class AutoConfigurationDemoTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(UserAppConfiguration.class)
            .withConfiguration(AutoConfigurations.of(
                    AuditMetricsAutoConfiguration.class,
                    GreetingAutoConfiguration.class,
                    StorageBackendAutoConfiguration.class));

    @Test
    void autoConfigurationProvidesDefaultGreetingAndReactsToUserBean() {
        contextRunner.run(context -> {
            assertTrue(context.containsBean("defaultGreetingService"));
            assertFalse(context.containsBean("customGreetingService"));
            assertEquals("auto-configured-greeting", context.getBean(GreetingService.class).greet());

            FeatureSummary summary = context.getBean(FeatureSummary.class);
            assertEquals("enabled-by-user-config", summary.flagState());
        });
    }

    @Test
    void userConfigurationOverridesAutoConfigurationDefaultGreeting() {
        contextRunner
                .withPropertyValues("demo.custom-greeting.enabled=true")
                .run(context -> {
                    assertTrue(context.containsBean("customGreetingService"));
                    assertFalse(context.containsBean("defaultGreetingService"));
                    assertEquals("user-custom-greeting", context.getBean(GreetingService.class).greet());
                });
    }

    @Test
    void autoConfigurationBacksOffWhenUserBeanIsMissing() {
        contextRunner
                .withPropertyValues("demo.user-feature.enabled=false")
                .run(context -> {
                    assertFalse(context.containsBean("userFeatureFlag"));
                    assertFalse(context.containsBean("featureSummary"));
                });
    }

    @Test
    void autoConfigureAfterOrdersStorageBeforeAuditMetrics() {
        contextRunner.run(context -> {
            assertNotNull(context.getBean(StorageBackend.class));
            AuditMetrics metrics = context.getBean(AuditMetrics.class);
            assertEquals("metrics-for-default-storage", metrics.target());
        });
    }

    @Test
    void auditMetricsBacksOffWhenPrecedingStorageAutoConfigurationIsDisabled() {
        contextRunner
                .withPropertyValues("demo.storage.enabled=false")
                .run(context -> {
                    assertFalse(context.containsBean("storageBackend"));
                    assertFalse(context.containsBean("auditMetrics"));
                });
    }
}
