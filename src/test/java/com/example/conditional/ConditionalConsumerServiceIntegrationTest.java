package com.example.conditional;

import com.example.conditional.ConditionalConfiguration.ConditionalAuditSink;
import com.example.conditional.ConditionalConfiguration.JdbcClassSupport;
import com.example.conditional.ConditionalConfiguration.StorageRouter;
import com.example.conditional.DynamicPluginRegistrar.DynamicPlugin;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "lab.notifier.email.enabled=true",
                "lab.audit.enabled=true",
                "lab.feature.mode=advanced",
                "lab.feature.workers=4",
                "lab.custom.flag=enable-magic",
                "lab.dynamic.plugin.enabled=true",
                "lab.storage.type=s3"
        }
)
@ActiveProfiles("sms")
class ConditionalConsumerServiceIntegrationTest {

    @Autowired
    ConditionalConsumerService consumer;

    @Autowired(required = false)
    ConditionalAuditSink conditionalAuditSink;

    @Autowired(required = false)
    JdbcClassSupport jdbcClassSupport;

    @Autowired(required = false)
    DynamicPlugin dynamicPlugin;

    @Autowired
    StorageRouter storageRouter;

    @Test
    void fullSpringBootContextWiresAllEnabledConditionalBeans() {
        assertNotNull(conditionalAuditSink);
        assertNotNull(jdbcClassSupport);
        assertNotNull(dynamicPlugin);
        assertEquals("s3", storageRouter.delegate().type());

        assertEquals("local", consumer.primaryStorage.type());
        assertEquals("s3", consumer.s3Storage.type());

        List<String> channels = consumer.notifiers.stream().map(Notifier::channel).toList();
        assertTrue(channels.containsAll(List.of("email", "sms")));
        assertEquals(2, channels.size());

        assertTrue(consumer.expressionFeatureService.isPresent());
        assertNotNull(consumer.magicFlagService.getIfAvailable());
        assertNull(consumer.webOnlyWorker);
    }
}
