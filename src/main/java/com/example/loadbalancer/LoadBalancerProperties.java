package com.example.loadbalancer;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * 🧩 Typed configuration registry for client-side load balancing:
 * Binds logical service names under app.loadbalancer.services.<name> (from application.yml)
 * to their ordered list of concrete backend instance URIs.
 */
@ConfigurationProperties(prefix = "app.loadbalancer")
public record LoadBalancerProperties(Map<String, List<URI>> services) {

    public LoadBalancerProperties {
        services = services == null ? Map.of() : Map.copyOf(services);
    }

    public boolean hasService(String serviceName) {
        return serviceName != null && services.containsKey(serviceName);
    }

    /**
     * ✅ Returns the configured instance URIs for a logical service host, failing fast
     * if the service is registered with an empty instance list.
     */
    public List<URI> instancesFor(String serviceName) {
        List<URI> instances = services.get(serviceName);
        if (instances == null || instances.isEmpty()) {
            throw new IllegalStateException(
                    "No backend instances configured for logical service '" + serviceName + "'");
        }
        return instances;
    }
}
