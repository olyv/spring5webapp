package com.example.environment;

import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 🛡️ Exports configuration properties through a masked {@link Environment} view:
 * Wraps the application's ConfigurableEnvironment via {@link MaskedEnvironment#wrap}
 * so any external export sees "******" for keys containing "password" or "secret",
 * while the primary Environment and DataSource retain the real credentials.
 */
@Service
public class ConfigExportService {

    private final ConfigurableEnvironment maskedEnvironment;

    public ConfigExportService(ConfigurableEnvironment environment) {
        this.maskedEnvironment = MaskedEnvironment.wrap(environment);
    }

    /**
     * ✅ Reads a single property through the masked Environment view.
     */
    public String readProperty(String key) {
        return maskedEnvironment.getProperty(key);
    }

    /**
     * ✅ Collects all properties matching the given prefixes (in Environment precedence order)
     * from the masked PropertySources so sensitive credentials are never leaked externally.
     */
    public Map<String, String> exportByPrefixes(String... prefixes) {
        Map<String, String> exported = new LinkedHashMap<>();
        for (PropertySource<?> propertySource : maskedEnvironment.getPropertySources()) {
            if (propertySource instanceof EnumerablePropertySource<?> enumerable) {
                for (String key : enumerable.getPropertyNames()) {
                    if (matchesAnyPrefix(key, prefixes) && !exported.containsKey(key)) {
                        String value = maskedEnvironment.getProperty(key);
                        if (value != null) {
                            exported.put(key, value);
                        }
                    }
                }
            }
        }
        return Collections.unmodifiableMap(exported);
    }

    public Environment getMaskedEnvironment() {
        return maskedEnvironment;
    }

    private boolean matchesAnyPrefix(String key, String... prefixes) {
        for (String prefix : prefixes) {
            if (key.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
