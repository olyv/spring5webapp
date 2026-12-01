package com.example.environment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * ⚙️ EnvironmentPostProcessor for single-DataSource multi-DB selection:
 * Registered via META-INF/spring.factories (the discovery mechanism used by
 * SpringFactoriesEnvironmentPostProcessorsFactory in Spring Boot 3.4)
 * so it runs during SpringApplication environment preparation — BEFORE any BeanDefinition
 * or DataSource bean is created.
 *
 * Reads app.datasource.active (defaulting to "postgres") and maps every key under
 * app.datasource.<active>.* onto spring.datasource.*, allowing one DataSource and one
 * Spring Data UserRepository to target either database without NoUniqueBeanDefinitionException.
 */
public class MultiDatasourceEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String ACTIVE_PROPERTY = "app.datasource.active";
    static final String MAPPED_PROPERTY_SOURCE_NAME = "activeDatasourceProperties";
    private static final String INLINED_TEST_PROPERTIES = "Inlined Test Properties";

    /**
     * 🔄 Run immediately AFTER ConfigDataEnvironmentPostProcessor:
     * ConfigDataEnvironmentPostProcessor loads application.yml / application.properties.
     * Ordering after it ensures app.datasource.* properties are already present in the Environment.
     */
    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String active = environment.getProperty(ACTIVE_PROPERTY, "postgres")
                .trim()
                .toLowerCase(Locale.ROOT);

        String sourcePrefix = "app.datasource." + active + ".";
        Map<String, Object> mappedProperties = collectPrefixedProperties(environment, sourcePrefix);

        if (mappedProperties.isEmpty()) {
            throw new IllegalStateException(
                    "No datasource properties found for " + ACTIVE_PROPERTY + "=" + active
                            + " (expected keys under '" + sourcePrefix + "')");
        }

        // Verify the selected block at least defines a JDBC URL before Spring Boot tries to build a DataSource.
        if (!StringUtils.hasText(String.valueOf(mappedProperties.getOrDefault("spring.datasource.url", "")))) {
            throw new IllegalStateException(
                    "Missing required property '" + sourcePrefix + "url' for active datasource '" + active + "'");
        }

        MutablePropertySources propertySources = environment.getPropertySources();
        MapPropertySource mappedSource = new MapPropertySource(MAPPED_PROPERTY_SOURCE_NAME, mappedProperties);

        // Preserve explicit test overrides (Inlined Test Properties) if present, while beating application.yml.
        if (propertySources.contains(INLINED_TEST_PROPERTIES)) {
            propertySources.addAfter(INLINED_TEST_PROPERTIES, mappedSource);
        } else {
            propertySources.addFirst(mappedSource);
        }
    }

    private Map<String, Object> collectPrefixedProperties(ConfigurableEnvironment environment, String sourcePrefix) {
        Map<String, Object> mapped = new LinkedHashMap<>();
        for (PropertySource<?> propertySource : environment.getPropertySources()) {
            if (propertySource instanceof EnumerablePropertySource<?> enumerable) {
                for (String key : enumerable.getPropertyNames()) {
                    if (key.startsWith(sourcePrefix)) {
                        String targetKey = "spring.datasource." + key.substring(sourcePrefix.length());
                        // Resolve through Environment so higher-precedence overrides (e.g., test/CLI props) win.
                        mapped.putIfAbsent(targetKey, environment.getProperty(key));
                    }
                }
            }
        }
        return mapped;
    }
}
