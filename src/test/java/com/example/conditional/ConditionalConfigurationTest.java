package com.example.conditional;

import com.example.conditional.ConditionalConfiguration.ConditionalAuditSink;
import com.example.conditional.ConditionalConfiguration.ExpressionFeatureService;
import com.example.conditional.ConditionalConfiguration.JdbcClassSupport;
import com.example.conditional.ConditionalConfiguration.MagicFlagService;
import com.example.conditional.ConditionalConfiguration.MissingLibAuditSink;
import com.example.conditional.ConditionalConfiguration.NonWebWorker;
import com.example.conditional.ConditionalConfiguration.ResourceBackedBean;
import com.example.conditional.ConditionalConfiguration.StorageRouter;
import com.example.conditional.DynamicPluginRegistrar.DynamicPlugin;
import com.example.conditional.Notifier.EmailNotifier;
import com.example.conditional.Notifier.FallbackNotifier;
import com.example.conditional.Notifier.SmsNotifier;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConditionalConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ConditionalConfiguration.class, ConditionalConsumerService.class);

    @Test
    void defaultContextUsesFallbackAndNonWebDefaults() {
        contextRunner.run(context -> {
            assertInstanceOf(FallbackNotifier.class, context.getBean(Notifier.class));
            assertEquals(1, context.getBeansOfType(Notifier.class).size());

            assertNotNull(context.getBean(JdbcClassSupport.class));
            assertNotNull(context.getBean(MissingLibAuditSink.class));
            assertNotNull(context.getBean(ResourceBackedBean.class));
            assertNotNull(context.getBean(NonWebWorker.class));
            assertEquals("local", context.getBean(StorageRouter.class).delegate().type());

            assertFalse(context.containsBean("conditionalAuditSink"));
            assertFalse(context.containsBean("kafkaAuditSink"));
            assertFalse(context.containsBean("webOnlyWorker"));
            assertFalse(context.containsBean("expressionFeatureService"));
            assertFalse(context.containsBean("magicFlagService"));
            assertFalse(context.containsBean("dynamicPlugin"));

            ConditionalConsumerService consumer = context.getBean(ConditionalConsumerService.class);
            assertEquals("local", consumer.primaryStorage.type());
            assertEquals("s3", consumer.s3Storage.type());
            assertEquals(List.of("fallback"), consumer.notifiers.stream().map(Notifier::channel).toList());
            assertTrue(consumer.expressionFeatureService.isEmpty());
            assertNull(consumer.magicFlagService.getIfAvailable());
            assertNull(consumer.webOnlyWorker);
        });
    }

    @Test
    void conditionalOnPropertyActivatesEmailNotifierAndSuppressesFallback() {
        contextRunner
                .withPropertyValues("lab.notifier.email.enabled=true")
                .run(context -> {
                    assertInstanceOf(EmailNotifier.class, context.getBean(Notifier.class));
                    assertFalse(context.containsBean("fallbackNotifier"));

                    ConditionalConsumerService consumer = context.getBean(ConditionalConsumerService.class);
                    assertEquals(List.of("email"), consumer.notifiers.stream().map(Notifier::channel).toList());
                });
    }

    @Test
    void conditionalOnPropertyWithMatchIfMissingFalseSkipsBeanWhenMissingOrFalse() {
        contextRunner.run(context -> {
            assertFalse(context.containsBean("emailNotifier"));
            assertInstanceOf(FallbackNotifier.class, context.getBean(Notifier.class));
        });

        contextRunner
                .withPropertyValues("lab.notifier.email.enabled=false")
                .run(context -> {
                    assertFalse(context.containsBean("emailNotifier"));
                    assertInstanceOf(FallbackNotifier.class, context.getBean(Notifier.class));
                });
    }

    @Test
    void profileActivatesSmsNotifierAndSuppressesFallback() {
        contextRunner
                .withPropertyValues("spring.profiles.active=sms")
                .run(context -> {
                    assertInstanceOf(SmsNotifier.class, context.getBean(Notifier.class));
                    assertFalse(context.containsBean("fallbackNotifier"));

                    ConditionalConsumerService consumer = context.getBean(ConditionalConsumerService.class);
                    assertEquals(List.of("sms"), consumer.notifiers.stream().map(Notifier::channel).toList());
                });
    }

    @Test
    void multipleActiveNotifiersAreCollectedWithoutFallback() {
        contextRunner
                .withPropertyValues(
                        "lab.notifier.email.enabled=true",
                        "spring.profiles.active=sms")
                .run(context -> {
                    assertEquals(2, context.getBeansOfType(Notifier.class).size());
                    assertFalse(context.containsBean("fallbackNotifier"));

                    List<String> channels = context.getBean(ConditionalConsumerService.class)
                            .notifiers.stream().map(Notifier::channel).toList();
                    assertTrue(channels.containsAll(List.of("email", "sms")));
                });
    }

    @Test
    void conditionalOnBeanActivatesAuditSinkOnlyWhenAuditMarkerExists() {
        contextRunner
                .withPropertyValues("lab.audit.enabled=true")
                .run(context -> {
                    assertTrue(context.containsBean("auditMarker"));
                    assertNotNull(context.getBean(ConditionalAuditSink.class));
                });
    }

    @Test
    void conditionalOnExpressionRequiresBothModeAndWorkersGreaterThanOne() {
        contextRunner
                .withPropertyValues("lab.feature.mode=advanced", "lab.feature.workers=1")
                .run(context -> {
                    assertFalse(context.containsBean("expressionFeatureService"));
                    assertTrue(context.getBean(ConditionalConsumerService.class)
                            .expressionFeatureService.isEmpty());
                });

        contextRunner
                .withPropertyValues("lab.feature.mode=advanced", "lab.feature.workers=3")
                .run(context -> {
                    assertNotNull(context.getBean(ExpressionFeatureService.class));
                    assertTrue(context.getBean(ConditionalConsumerService.class)
                            .expressionFeatureService.isPresent());
                });
    }

    @Test
    void customConditionAndProgrammaticRegistrarActivateOnlyWhenFlagged() {
        contextRunner
                .withPropertyValues(
                        "lab.custom.flag=enable-magic",
                        "lab.dynamic.plugin.enabled=true",
                        "lab.storage.type=s3")
                .run(context -> {
                    assertNotNull(context.getBean(MagicFlagService.class));
                    assertEquals("dynamic-plugin", context.getBean(DynamicPlugin.class).pluginName());
                    assertEquals("s3", context.getBean(StorageRouter.class).delegate().type());

                    ConditionalConsumerService consumer = context.getBean(ConditionalConsumerService.class);
                    assertNotNull(consumer.magicFlagService.getIfAvailable());
                });
    }

    @Test
    void classpathResourceAndNonWebConditionsAreEvaluated() {
        contextRunner.run(context -> {
            assertTrue(context.containsBean("missingLibAuditSink"));
            assertFalse(context.containsBean("kafkaAuditSink"));
            assertTrue(context.containsBean("resourceBackedBean"));
            assertFalse(context.containsBean("missingResourceBean"));
            assertTrue(context.containsBean("nonWebWorker"));
            assertFalse(context.containsBean("webOnlyWorker"));
        });
    }
}
