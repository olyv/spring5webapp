package com.example.beans.scope;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 🔄 Prototype-scoped bean:
 * Spring creates a fresh instance on every request and invokes @PostConstruct on each,
 * but does NOT track prototype instances afterward and skips @PreDestroy on context shutdown.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class PdfBuffer {

    final UUID id = UUID.randomUUID();
    private final LifecycleTracker tracker;

    public PdfBuffer(LifecycleTracker tracker) {
        this.tracker = tracker;
    }

    @PostConstruct
    void init() {
        tracker.recordInit("PdfBuffer");
    }

    @PreDestroy
    void destroy() {
        tracker.recordDestroy("PdfBuffer");
    }
}
