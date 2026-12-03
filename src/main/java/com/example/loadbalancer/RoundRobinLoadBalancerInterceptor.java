package com.example.loadbalancer;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.support.HttpRequestWrapper;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 🔄 Plain-Spring client-side round-robin {@link ClientHttpRequestInterceptor}:
 * Intercepts outbound RestClient requests whose host matches a logical service in
 * {@link LoadBalancerProperties} (for example, http://inventory-service/items), selects the
 * next backend instance via an {@link AtomicInteger} counter, and rewrites the target URI
 * using {@link HttpRequestWrapper}.
 */
public class RoundRobinLoadBalancerInterceptor implements ClientHttpRequestInterceptor {

    private final LoadBalancerProperties properties;
    private final ConcurrentHashMap<String, AtomicInteger> serviceCounters = new ConcurrentHashMap<>();

    public RoundRobinLoadBalancerInterceptor(LoadBalancerProperties properties) {
        this.properties = properties;
    }

    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution) throws IOException {

        URI originalUri = request.getURI();
        String serviceHost = originalUri.getHost();

        // Pass through requests targeting concrete hosts not managed by the registry.
        if (!properties.hasService(serviceHost)) {
            return execution.execute(request, body);
        }

        URI targetInstance = chooseInstance(serviceHost);
        URI rewrittenUri = rewriteUri(originalUri, targetInstance);

        // HttpRequestWrapper preserves headers and HTTP method while substituting the resolved URI.
        HttpRequest wrappedRequest = new HttpRequestWrapper(request) {
            @Override
            public URI getURI() {
                return rewrittenUri;
            }
        };

        return execution.execute(wrappedRequest, body);
    }

    /**
     * ✅ Thread-safe round-robin selection per logical service:
     * Math.floorMod prevents negative array indices if the AtomicInteger wraps past Integer.MAX_VALUE.
     */
    URI chooseInstance(String serviceHost) {
        List<URI> instances = properties.instancesFor(serviceHost);
        AtomicInteger counter = serviceCounters.computeIfAbsent(serviceHost, ignored -> new AtomicInteger(0));
        int index = Math.floorMod(counter.getAndIncrement(), instances.size());
        return instances.get(index);
    }

    /**
     * ✅ Replaces only scheme, host, and port so the original path and query parameters stay intact.
     * build(true) keeps already-encoded URI components from being double-encoded.
     */
    static URI rewriteUri(URI originalUri, URI targetInstance) {
        return UriComponentsBuilder.fromUri(originalUri)
                .scheme(targetInstance.getScheme())
                .host(targetInstance.getHost())
                .port(targetInstance.getPort())
                .build(true)
                .toUri();
    }
}
