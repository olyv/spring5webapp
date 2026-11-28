package com.example.conditional;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotationMetadata;

/**
 * Demonstrates programmatic bean registration via {@link ImportBeanDefinitionRegistrar}.
 */
public class DynamicPluginRegistrar implements ImportBeanDefinitionRegistrar, EnvironmentAware {

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void registerBeanDefinitions(AnnotationMetadata importingClassMetadata, BeanDefinitionRegistry registry) {
        boolean enabled = Boolean.TRUE.equals(
                environment.getProperty("lab.dynamic.plugin.enabled", Boolean.class, false));
        if (enabled && !registry.containsBeanDefinition("dynamicPlugin")) {
            registry.registerBeanDefinition("dynamicPlugin", new RootBeanDefinition(DynamicPlugin.class));
        }
    }

    public static class DynamicPlugin {
        public String pluginName() {
            return "dynamic-plugin";
        }
    }
}
