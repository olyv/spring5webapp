package com.example.beans.scope;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Records @PostConstruct and @PreDestroy callbacks fired by Spring for scope verification.
 */
@Component
public class LifecycleTracker {

    final List<String> initialized = new ArrayList<>();
    final List<String> destroyed = new ArrayList<>();

    void recordInit(String beanName) {
        initialized.add(beanName);
    }

    void recordDestroy(String beanName) {
        destroyed.add(beanName);
    }
}
