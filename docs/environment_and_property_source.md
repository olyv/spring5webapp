# Spring `Environment`, `EnvironmentPostProcessor`, and `PropertySource` Masking

The `com.example.environment` package demonstrates how Spring Boot's `Environment` and `PropertySource` abstractions work together before and after bean creation to solve two real-world problems:

1. Selecting between multiple database configurations (`app.datasource.oracle.*` and `app.datasource.postgres.*`) using a **single** `DataSource` and a **single** Spring Data `UserRepository` without `NoUniqueBeanDefinitionException`.
2. Exposing a masked `PropertySource` view through `Environment` for external configuration export (`ConfigExportService`), while letting `DataSource` initialize with the real unmasked credentials.

## 1. Multi-Database Selection via `EnvironmentPostProcessor`

### Why an `EnvironmentPostProcessor`?
Spring Boot's `DataSourceAutoConfiguration` creates a `DataSource` bean from `spring.datasource.*` during bean registration/instantiation. If you define two `DataSource` beans manually without `@Primary` or qualifiers, Spring throws `NoUniqueBeanDefinitionException` when wiring `JdbcTemplate` or a Spring Data repository like `UserRepository`.

By using an `EnvironmentPostProcessor`, we normalize the configuration **before** the `ApplicationContext` refreshes or creates any bean definitions:

* `src/main/resources/application.yml` holds both `app.datasource.postgres.*` (H2 `MODE=PostgreSQL`) and `app.datasource.oracle.*` (H2 `MODE=Oracle`), controlled by `app.datasource.active: postgres`.
* `MultiDatasourceEnvironmentPostProcessor` is registered in `src/main/resources/META-INF/spring.factories` under `org.springframework.boot.env.EnvironmentPostProcessor` (unlike `@AutoConfiguration`, which moved to `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` in Boot 2.7/3.x, Spring Boot 3.4.0's `EnvironmentPostProcessorsFactory` still loads `EnvironmentPostProcessor` via `SpringFactoriesLoader` from `META-INF/spring.factories`).
* **Ordering matters:** `MultiDatasourceEnvironmentPostProcessor` implements `Ordered` with `ConfigDataEnvironmentPostProcessor.ORDER + 1`. Because `ConfigDataEnvironmentPostProcessor` is what loads `application.yml`, running immediately after it guarantees that `app.datasource.active` and both `app.datasource.<db>.*` blocks are already present in `environment.getPropertySources()`.
* It collects all keys under `app.datasource.<active>.*`, rewrites their prefix to `spring.datasource.*`, and adds a `MapPropertySource("activeDatasourceProperties", ...)` near the top of `MutablePropertySources` (preserving any `Inlined Test Properties` overrides).
* Result: Spring Boot sees a single `spring.datasource.*` configuration, creates a single `DataSource` bean, and binds `UserRepository` (`ListCrudRepository<AppUser, Long>`) cleanly.

## 2. Property Masking via `PropertySource`

### Why a Masked `Environment` View Instead of Mutating the Primary `Environment`?
If a masking `PropertySource` replaced `spring.datasource.password` inside the application's primary `ConfigurableEnvironment` before bean creation, `DataSourceProperties` / `HikariDataSource` would bind `"******"` instead of the real database password.

Instead, we decorate each `PropertySource<?>` inside a dedicated read-only `Environment` view:

* **`MaskingPropertySource`**: Extends `EnumerablePropertySource<PropertySource<?>>`. It delegates `getPropertyNames()` and `containsProperty(...)` to the wrapped `PropertySource`, and intercepts `getProperty(String name)`:
  * If the underlying value is `null`, it returns `null` so Spring's property resolver continues searching lower-precedence sources.
  * If the key name (case-insensitive) contains `"password"` or `"secret"`, it returns `"******"`.
  * Otherwise, it returns the underlying value untouched.
* **`MaskedEnvironment`**: Extends `AbstractEnvironment` and provides `MaskedEnvironment.wrap(ConfigurableEnvironment source)`. It mirrors the source environment's active profiles, conversion service, and ordered `PropertySource` stack—wrapping every source in `MaskingPropertySource` and re-attaching Spring Boot's `ConfigurationPropertySources` adapter on top.
* **`ConfigExportService`**: Injects the application's `ConfigurableEnvironment`, wraps it once via `MaskedEnvironment.wrap(...)`, and reads/exports properties exclusively through that masked `Environment` view.
  * Because `MaskedEnvironment` is not registered as an `Environment` bean in the `ApplicationContext`, Spring's own `Environment` stays unique and unmasked for `DataSource` initialization.

## 3. Running and Verifying with `@SpringBootTest`

Both database modes run in-memory via H2 compatibility modes (`MODE=PostgreSQL` and `MODE=Oracle`), requiring no external database containers:

* **`EnvironmentMultiDbPostgresIntegrationTest`**: Boots with the default `app.datasource.active: postgres` from `application.yml`. Verifies a single `DataSource` and single `UserRepository` bean, checks `HikariDataSource` has `MODE=PostgreSQL` and the unmasked `pg-super-secret-password`, saves/queries `AppUser` and confirms `INFORMATION_SCHEMA.SETTINGS` reports `PostgreSQL`, and asserts `ConfigExportService` returns `"******"` for all `password` and `secret` keys.
* **`EnvironmentMultiDbOracleIntegrationTest`**: Boots with `@SpringBootTest(properties = "app.datasource.active=oracle")`. Verifies the same `UserRepository` and single `DataSource` switch to `MODE=Oracle` with `ora-super-secret-password`, queries `AppUser` and confirms `Oracle` mode, and verifies `ConfigExportService` still masks sensitive keys.
