package com.example.configuration;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * ⚙️ Base @AutoConfiguration providing a StorageBackend bean.
 * AuditMetricsAutoConfiguration declares @AutoConfigureAfter(StorageBackendAutoConfiguration.class)
 * so this configuration is always evaluated first.
 */
@AutoConfiguration
public class StorageBackendAutoConfiguration {

    @Bean
    @ConditionalOnProperty(name = "demo.storage.enabled", havingValue = "true", matchIfMissing = true)
    public StorageBackend storageBackend() {
        return new StorageBackend("default-storage");
    }

    public record StorageBackend(String name) {}
}
