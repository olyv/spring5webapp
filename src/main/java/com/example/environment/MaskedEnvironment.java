package com.example.environment;

import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.AbstractEnvironment;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;

/**
 * 🧩 Masked Environment view backed by {@link MaskingPropertySource} decorators:
 * Mirrors the active profiles, conversion service, and ordered PropertySources of the
 * application's ConfigurableEnvironment, wrapping every source in MaskingPropertySource.
 *
 * Exposed as a factory (rather than a second Environment bean in the ApplicationContext)
 * so Spring's own Environment remains unique and unmasked for DataSource creation.
 */
public final class MaskedEnvironment extends AbstractEnvironment {

    private static final String CONFIGURATION_PROPERTIES_SOURCE = "configurationProperties";

    private MaskedEnvironment() {
    }

    /**
     * ✅ Builds a read-only masked Environment view over an existing ConfigurableEnvironment.
     * Every PropertySource (except Boot's attached configurationProperties adapter, which is
     * re-attached around the masked sources) is wrapped in a MaskingPropertySource.
     */
    public static ConfigurableEnvironment wrap(ConfigurableEnvironment source) {
        MaskedEnvironment masked = new MaskedEnvironment();
        masked.setActiveProfiles(source.getActiveProfiles());
        masked.setDefaultProfiles(source.getDefaultProfiles());
        masked.setConversionService(source.getConversionService());

        MutablePropertySources targetSources = masked.getPropertySources();
        for (PropertySource<?> propertySource : source.getPropertySources()) {
            if (CONFIGURATION_PROPERTIES_SOURCE.equals(propertySource.getName())) {
                continue;
            }
            targetSources.addLast(new MaskingPropertySource(propertySource));
        }

        // Re-attach Spring Boot's ConfigurationPropertySources adapter on top of the masked sources.
        ConfigurationPropertySources.attach(masked);
        return masked;
    }
}
