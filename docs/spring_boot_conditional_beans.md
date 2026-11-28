# Spring Boot Conditional Bean Registration

Spring Boot evaluates `@Conditional` annotations during **bean definition registration** (before regular beans are instantiated). Understanding the evaluation timeline prevents missing beans and `NoUniqueBeanDefinitionException`.

## 1. Startup Lifecycle Phases

1. **Phase 1 — User `@Configuration`:** Application configuration classes and component-scanned beans are processed first. Do not rely on evaluation order across—or even within—user `@Configuration` classes for `@ConditionalOnBean` / `@ConditionalOnMissingBean`.
2. **Phase 2 — `@AutoConfiguration`:** Auto-configuration classes listed in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (and not picked up as regular `@Configuration` via `@ComponentScan`) run *after* all user `@Configuration` beans are registered. Ordering between auto-configurations is controlled via `@AutoConfiguration(after = ...)` (or `@AutoConfigureAfter`).
3. **Phase 3 — Post-Processing & Bean Instantiation:** Once bean definitions from Phases 1 and 2 are registered, `BeanFactoryPostProcessor`s run, and then Spring instantiates beans and injects constructor or `@Bean` method parameters.

## 2. Key Conditional Annotations

* **`@ConditionalOnProperty`**: Registers a bean based on property values in `application.properties`.
  * `matchIfMissing = false` (the default) is safest for opt-in features; use `matchIfMissing = true` for opt-out defaults.
  * To choose between implementations in user `@Configuration` without fragile bean-ordering dependencies, pair complementary property values (e.g., `havingValue = "true", matchIfMissing = true` on the default and `havingValue = "false"` on the alternative) instead of `@ConditionalOnMissingBean`.
* **`@ConditionalOnMissingBean`**: Registers a fallback bean only if no bean of that type is already in the registry.
  * **Best practice:** Use inside `@AutoConfiguration` so starters back off when the app defines its own bean. Avoid pairing it with `@ConditionalOnProperty` inside regular `@Configuration` classes.
* **`@ConditionalOnBean`**: Registers a bean only if a required bean definition *already exists* at evaluation time.
  * **Best practice:** Use inside `@AutoConfiguration` (combined with `after = ...` if depending on another auto-configured bean). Inside user `@Configuration`, it evaluates in Phase 1 and misses beans registered later in Phase 2.

## 3. Handling Optional Dependencies (`ObjectProvider<T>`)

Instead of using `@ConditionalOnBean` inside application `@Configuration`, inject `ObjectProvider<T>`:

```java
@Bean
public PricingMetricsCollector metricsCollector(ObjectProvider<PricingEngine> engineProvider) {
    return new PricingMetricsCollector(engineProvider.getIfAvailable());
}
```

* Resolves during **Phase 3 (Instantiation)**—after both user and auto-configurations have registered their beans.
* `getIfAvailable()` returns `null` when **0** matching beans exist (preventing `NoSuchBeanDefinitionException`), though it still throws `NoUniqueBeanDefinitionException` if multiple non-`@Primary` beans match (use `getIfUnique()` or `stream()` when multiple candidates may exist).
* Pass `ObjectProvider<T>` directly into a bean if you want lazy lookup per call rather than resolving once at instantiation.

## 4. Quick Rule of Thumb

* **Application Code (`@Configuration`):** Stick to `@ConditionalOnProperty`, `@Profile`, and `ObjectProvider<T>` (or `Optional<T>`).
* **Starters & Shared Modules (`@AutoConfiguration`):** Register classes in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` and use `@ConditionalOnMissingBean`, `@ConditionalOnBean`, and `@AutoConfiguration(after = ...)`.
