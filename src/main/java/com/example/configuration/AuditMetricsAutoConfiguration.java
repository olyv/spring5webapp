package com.example.configuration;

import com.example.configuration.StorageBackendAutoConfiguration.StorageBackend;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * ⏱️ @AutoConfigureAfter(StorageBackendAutoConfiguration.class):
 * Listed first in AutoConfiguration.imports and named alphabetically before StorageBackendAutoConfiguration,
 * yet Spring Boot evaluates StorageBackendAutoConfiguration first because of @AutoConfigureAfter.
 * That guarantees @ConditionalOnBean(StorageBackend.class) sees StorageBackend when present.
 */
@AutoConfiguration
@AutoConfigureAfter(StorageBackendAutoConfiguration.class)
public class AuditMetricsAutoConfiguration {

    @Bean
    @ConditionalOnBean(StorageBackend.class)
    public AuditMetrics auditMetrics(StorageBackend storageBackend) {
        return new AuditMetrics("metrics-for-" + storageBackend.name());
    }

    public record AuditMetrics(String target) {}
}
