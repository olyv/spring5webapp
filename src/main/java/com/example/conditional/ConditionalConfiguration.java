package com.example.conditional;

import com.example.conditional.Notifier.EmailNotifier;
import com.example.conditional.Notifier.FallbackNotifier;
import com.example.conditional.Notifier.SmsNotifier;
import com.example.conditional.StorageClient.LocalStorageClient;
import com.example.conditional.StorageClient.S3StorageClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnResource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 🧩 @Import(DynamicPluginRegistrar.class):
 * Brings in a programmatic ImportBeanDefinitionRegistrar alongside standard @Bean methods.
 * DynamicPluginRegistrar inspects the Environment at startup and registers a DynamicPlugin
 * BeanDefinition only when lab.dynamic.plugin.enabled=true.
 */
@Configuration
@Import(DynamicPluginRegistrar.class)
public class ConditionalConfiguration {

    /**
     * ✅ @ConditionalOnProperty:
     * Registers EmailNotifier only when lab.notifier.email.enabled is explicitly "true".
     * With matchIfMissing = false (the default), omitting the property leaves this bean unregistered.
     */
    @Bean
    @ConditionalOnProperty(name = "lab.notifier.email.enabled", havingValue = "true", matchIfMissing = false)
    public Notifier emailNotifier() {
        return new EmailNotifier();
    }

    /**
     * ✅ @Profile("sms"):
     * Registers SmsNotifier only when the "sms" Spring profile is active.
     * Under the hood, @Profile itself uses @Conditional(ProfileCondition.class).
     */
    @Bean
    @Profile("sms")
    public Notifier smsNotifier() {
        return new SmsNotifier();
    }

    /**
     * 🔄 @ConditionalOnMissingBean(Notifier.class):
     * Provides a default fallback Notifier only if no other Notifier bean has already been registered
     * (e.g., neither emailNotifier nor smsNotifier matched).
     * Declared after the primary Notifier candidates so Spring evaluates those first.
     */
    @Bean
    @ConditionalOnMissingBean(Notifier.class)
    public Notifier fallbackNotifier() {
        return new FallbackNotifier();
    }

    /**
     * ✅ @ConditionalOnClass(JdbcTemplate.class):
     * Registers JdbcClassSupport only when JdbcTemplate is present on the classpath.
     * Checked via ASM bytecode metadata so the class is not loaded unless needed.
     */
    @Bean
    @ConditionalOnClass(JdbcTemplate.class)
    public JdbcClassSupport jdbcClassSupport() {
        return new JdbcClassSupport();
    }

    /**
     * ✅ Prerequisite bean toggled via @ConditionalOnProperty:
     * Registers AuditMarker only when lab.audit.enabled=true,
     * serving as the trigger bean for conditionalAuditSink below.
     */
    @Bean
    @ConditionalOnProperty(name = "lab.audit.enabled", havingValue = "true")
    public AuditMarker auditMarker() {
        return new AuditMarker();
    }

    /**
     * ✅ @ConditionalOnBean(AuditMarker.class):
     * Registers ConditionalAuditSink only if an AuditMarker bean is already present in the context.
     * Depends on a user-defined bean in the same configuration because user @Configuration classes
     * are evaluated before Spring Boot @AutoConfiguration beans.
     */
    @Bean
    @ConditionalOnBean(AuditMarker.class)
    public ConditionalAuditSink conditionalAuditSink(AuditMarker auditMarker) {
        return new ConditionalAuditSink(auditMarker);
    }

    /**
     * ✅ @ConditionalOnMissingClass:
     * Registers a fallback bean only when the named class is absent from the classpath.
     * Useful when providing degraded/noop behavior without optional dependencies.
     */
    @Bean
    @ConditionalOnMissingClass("com.example.nonexistent.KafkaClient")
    public MissingLibAuditSink missingLibAuditSink() {
        return new MissingLibAuditSink();
    }

    /**
     * ⚠️ @ConditionalOnClass(name = ...):
     * Skipped unless the named class exists on the classpath.
     * Uses a String class name so referencing an absent library does not cause ClassNotFoundException.
     */
    @Bean
    @ConditionalOnClass(name = "com.example.nonexistent.KafkaClient")
    public KafkaAuditSink kafkaAuditSink() {
        return new KafkaAuditSink();
    }

    /**
     * ✅ @ConditionalOnExpression:
     * Evaluates a SpEL expression combining multiple properties with defaults.
     * Registers ExpressionFeatureService only when mode is "advanced" AND workers > 1.
     */
    @Bean
    @ConditionalOnExpression("'${lab.feature.mode:basic}' == 'advanced' && ${lab.feature.workers:1} > 1")
    public ExpressionFeatureService expressionFeatureService() {
        return new ExpressionFeatureService();
    }

    /**
     * ✅ @ConditionalOnResource (present):
     * Registers ResourceBackedBean because classpath:application.properties exists in resources.
     */
    @Bean
    @ConditionalOnResource(resources = "classpath:application.properties")
    public ResourceBackedBean resourceBackedBean() {
        return new ResourceBackedBean();
    }

    /**
     * ⚠️ @ConditionalOnResource (missing):
     * Skipped because classpath:nonexistent.properties does not exist on the classpath.
     */
    @Bean
    @ConditionalOnResource(resources = "classpath:nonexistent.properties")
    public MissingResourceBean missingResourceBean() {
        return new MissingResourceBean();
    }

    /**
     * ✅ @ConditionalOnNotWebApplication:
     * Registers NonWebWorker when the application is not running in a Servlet or Reactive web context
     * (true here because spring-boot-starter-web/webflux is not on the classpath).
     */
    @Bean
    @ConditionalOnNotWebApplication
    public NonWebWorker nonWebWorker() {
        return new NonWebWorker();
    }

    /**
     * ⚠️ @ConditionalOnWebApplication:
     * Skipped in this non-web JDBC application; matches only in a Servlet or Reactive web context.
     */
    @Bean
    @ConditionalOnWebApplication
    public WebOnlyWorker webOnlyWorker() {
        return new WebOnlyWorker();
    }

    /**
     * ✅ Custom @Conditional(OnMagicFlagCondition.class):
     * Delegates bean registration to a custom Spring Condition implementation,
     * registering MagicFlagService only when OnMagicFlagCondition#matches returns true.
     */
    @Bean
    @Conditional(OnMagicFlagCondition.class)
    public MagicFlagService magicFlagService() {
        return new MagicFlagService();
    }

    /**
     * ✅ @Primary:
     * Marks LocalStorageClient as the default StorageClient when multiple candidates exist,
     * preventing NoUniqueBeanDefinitionException for unqualified injection points.
     */
    @Bean
    @Primary
    public StorageClient localStorageClient() {
        return new LocalStorageClient();
    }

    /**
     * ✅ Named bean for @Qualifier("s3StorageClient"):
     * Registers a second StorageClient candidate that consumers can explicitly select
     * by qualifier to override @Primary.
     */
    @Bean("s3StorageClient")
    public StorageClient s3StorageClient() {
        return new S3StorageClient();
    }

    /**
     * 🔄 Factory @Bean with @Value:
     * Chooses the StorageClient implementation dynamically at startup based on lab.storage.type
     * (defaulting to "local") and wraps it in StorageRouter.
     */
    @Bean
    public StorageRouter configuredStorageRouter(@Value("${lab.storage.type:local}") String type) {
        StorageClient delegate = "s3".equalsIgnoreCase(type)
                ? new S3StorageClient()
                : new LocalStorageClient();
        return new StorageRouter(delegate);
    }

    public static class JdbcClassSupport {}
    public static class AuditMarker {}
    public record ConditionalAuditSink(AuditMarker marker) {}
    public static class MissingLibAuditSink {}
    public static class KafkaAuditSink {}
    public static class ExpressionFeatureService {}
    public static class ResourceBackedBean {}
    public static class MissingResourceBean {}
    public static class NonWebWorker {}
    public static class WebOnlyWorker {}
    public static class MagicFlagService {}
    public record StorageRouter(StorageClient delegate) {}
}
