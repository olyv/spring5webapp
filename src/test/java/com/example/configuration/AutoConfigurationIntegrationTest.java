package com.example.configuration;

import com.example.configuration.AuditMetricsAutoConfiguration.AuditMetrics;
import com.example.configuration.GreetingAutoConfiguration.FeatureSummary;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = "demo.custom-greeting.enabled=true")
class AutoConfigurationIntegrationTest {

    @Autowired
    GreetingService greetingService;

    @Autowired
    FeatureSummary featureSummary;

    @Autowired
    AuditMetrics auditMetrics;

    @Test
    void springBootApplicationRespectsConfigurationAndAutoConfigureAfterOrdering() {
        assertEquals("user-custom-greeting", greetingService.greet());
        assertEquals("enabled-by-user-config", featureSummary.flagState());
        assertEquals("metrics-for-default-storage", auditMetrics.target());
    }
}
