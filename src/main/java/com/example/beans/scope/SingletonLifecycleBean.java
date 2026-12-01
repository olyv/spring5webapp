package com.example.beans.scope;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * ✅ Singleton-scoped bean:
 * Spring manages its full lifecycle, calling both @PostConstruct on startup
 * and @PreDestroy when the ApplicationContext closes.
 */
@Component
public class SingletonLifecycleBean {

    final UUID id = UUID.randomUUID();
    private final LifecycleTracker tracker;

    public SingletonLifecycleBean(LifecycleTracker tracker) {
        this.tracker = tracker;
    }

    @PostConstruct
    void init() {
        tracker.recordInit("SingletonLifecycleBean");
    }

    @PreDestroy
    void destroy() {
        tracker.recordDestroy("SingletonLifecycleBean");
    }
}
