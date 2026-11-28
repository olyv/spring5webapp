# `@Configuration`, `@AutoConfiguration`, and `@AutoConfigureAfter`

The `com.example.configuration` package demonstrates how application-level `@Configuration` interacts with Spring Boot `@AutoConfiguration` classes and how auto-configurations are ordered relative to one another.

## 1. Registration & Why `META-INF/.../AutoConfiguration.imports` Matters

* `UserAppConfiguration` is annotated with `@Configuration`, so `@SpringBootApplication`'s `@ComponentScan` picks it up during **Phase 1** (user configuration).
* `GreetingAutoConfiguration`, `StorageBackendAutoConfiguration`, and `AuditMetricsAutoConfiguration` are annotated with `@AutoConfiguration` and listed in `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.
* **How Spring Boot discovers them:** `@EnableAutoConfiguration` (included in `@SpringBootApplication`) delegates to `AutoConfigurationImportSelector`, which calls `ImportCandidates.load(AutoConfiguration.class, classLoader)` rather than using `@ComponentScan`. That loader specifically reads `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (the Spring Boot 2.7+/3.x replacement for `META-INF/spring.factories`).
* **Why excluding them from `@ComponentScan` matters:** Because these classes live under `com.example`, `@SpringBootApplication`'s `@ComponentScan` would normally load them in Phase 1 as regular `@Configuration` classes—breaking `@ConditionalOnMissingBean` and `@AutoConfigureAfter`. Spring Boot's `AutoConfigurationExcludeFilter` checks that `.imports` file and skips those classes during `@ComponentScan` so they load only in **Phase 2** (auto-configuration).
* **Why `META-INF` and `src/main/resources`:** `META-INF/` is the standard Java JAR metadata directory (alongside `MANIFEST.MF` and `META-INF/services/`). Storing descriptors there keeps framework metadata separate from Java packages and lets `ClassLoader.getResources(...)` merge `.imports` files across all JARs on the classpath. Maven/Gradle copies `src/main/resources/META-INF/...` directly to `META-INF/...` at the classpath root (`target/classes` / packaged JAR).

## 2. User `@Configuration` vs `@AutoConfiguration`

`UserAppConfiguration` and `GreetingAutoConfiguration` demonstrate both directions of interaction:

* **User bean overrides auto-configured default (`@ConditionalOnMissingBean`):**
  * `GreetingAutoConfiguration.defaultGreetingService()` registers `"auto-configured-greeting"` with `@ConditionalOnMissingBean(GreetingService.class)`.
  * When `demo.custom-greeting.enabled=true`, `UserAppConfiguration.customGreetingService()` registers `"user-custom-greeting"` in Phase 1. When `GreetingAutoConfiguration` runs in Phase 2, it sees `GreetingService` already exists and backs off.
  * When `demo.custom-greeting.enabled` is omitted (`matchIfMissing = false`), `defaultGreetingService()` provides the fallback `GreetingService`.
* **Auto-configuration reacts to user bean (`@ConditionalOnBean`):**
  * `UserAppConfiguration.userFeatureFlag()` registers `UserFeatureFlag("enabled-by-user-config")` when `demo.user-feature.enabled=true` (default `true` via `matchIfMissing = true`).
  * Because `GreetingAutoConfiguration` runs after `UserAppConfiguration`, `@ConditionalOnBean(UserFeatureFlag.class)` on `featureSummary(UserFeatureFlag)` reliably sees `UserFeatureFlag` and registers `FeatureSummary`.
  * Setting `demo.user-feature.enabled=false` omits `UserFeatureFlag`, so `featureSummary` is not registered.

## 3. Ordering Auto-Configurations with `@AutoConfigureAfter`

`StorageBackendAutoConfiguration` and `AuditMetricsAutoConfiguration` demonstrate ordering between two `@AutoConfiguration` classes:

* `AuditMetricsAutoConfiguration` is named alphabetically before `StorageBackendAutoConfiguration` and is listed first in `AutoConfiguration.imports`.
* Because `AuditMetricsAutoConfiguration` declares `@AutoConfigureAfter(StorageBackendAutoConfiguration.class)`, Spring Boot sorts `StorageBackendAutoConfiguration` ahead of it.
* With `demo.storage.enabled=true` (`matchIfMissing = true`), `StorageBackendAutoConfiguration.storageBackend()` registers `StorageBackend("default-storage")` first, so `@ConditionalOnBean(StorageBackend.class)` on `AuditMetricsAutoConfiguration.auditMetrics(...)` matches and registers `AuditMetrics("metrics-for-default-storage")`.
* When `demo.storage.enabled=false`, `StorageBackend` is not created and `AuditMetrics` backs off cleanly.

## 4. Test Coverage

* **`AutoConfigurationDemoTest`**: Uses `ApplicationContextRunner` with `.withUserConfiguration(UserAppConfiguration.class)` and `.withConfiguration(AutoConfigurations.of(...))` to verify default auto-configuration, user override, backing off when `UserFeatureFlag` or `StorageBackend` is disabled, and `@AutoConfigureAfter` ordering.
* **`AutoConfigurationIntegrationTest`**: Uses `@SpringBootTest(properties = "demo.custom-greeting.enabled=true")` to verify that full `@SpringBootApplication` startup excludes the `@AutoConfiguration` classes from `@ComponentScan`, evaluates `UserAppConfiguration` first, and applies `@AutoConfigureAfter`.
