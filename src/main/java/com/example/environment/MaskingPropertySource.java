package com.example.environment;

import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

import java.util.Locale;
import java.util.Objects;

/**
 * 🛡️ Decorator PropertySource that masks sensitive configuration values on read:
 * Any property key containing "password" or "secret" (case-insensitive) returns "******"
 * whenever the underlying delegate PropertySource holds a non-null value.
 *
 * Wrapping PropertySources in a dedicated MaskedEnvironment view keeps the application's
 * primary Environment unmasked so DataSource initialization still receives real credentials.
 */
public class MaskingPropertySource extends EnumerablePropertySource<PropertySource<?>> {

    public static final String MASK = "******";
    private static final String[] EMPTY_NAMES = new String[0];

    public MaskingPropertySource(PropertySource<?> delegate) {
        super(Objects.requireNonNull(delegate, "delegate PropertySource must not be null").getName(), delegate);
    }

    @Override
    public boolean containsProperty(String name) {
        return getSource().containsProperty(name);
    }

    /**
     * ✅ Intercepts property lookups by key name before returning values to callers.
     * Non-existent keys still return null so PropertySourcesPropertyResolver continues
     * searching lower-precedence PropertySources cleanly.
     */
    @Override
    public Object getProperty(String name) {
        Object value = getSource().getProperty(name);
        if (value != null && isSensitiveKey(name)) {
            return MASK;
        }
        return value;
    }

    @Override
    public String[] getPropertyNames() {
        if (getSource() instanceof EnumerablePropertySource<?> enumerable) {
            return enumerable.getPropertyNames();
        }
        return EMPTY_NAMES;
    }

    public static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT);
        return normalized.contains("password") || normalized.contains("secret");
    }
}
