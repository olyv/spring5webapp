package com.example.loadbalancer;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class RoundRobinLoadBalancerIntegrationTest {

    private static final AtomicInteger SERVER_1_HITS = new AtomicInteger(0);
    private static final AtomicInteger SERVER_2_HITS = new AtomicInteger(0);
    private static final List<String> SERVER_1_URIS = new CopyOnWriteArrayList<>();
    private static final List<String> SERVER_2_URIS = new CopyOnWriteArrayList<>();

    private static final HttpServer SERVER_1 = startServer("backend-1", SERVER_1_HITS, SERVER_1_URIS);
    private static final HttpServer SERVER_2 = startServer("backend-2", SERVER_2_HITS, SERVER_2_URIS);

    @Autowired
    RestClient restClient;

    @DynamicPropertySource
    static void registerBackendInstances(DynamicPropertyRegistry registry) {
        registry.add("app.loadbalancer.services.inventory-service[0]",
                () -> "http://localhost:" + SERVER_1.getAddress().getPort());
        registry.add("app.loadbalancer.services.inventory-service[1]",
                () -> "http://localhost:" + SERVER_2.getAddress().getPort());
    }

    @AfterAll
    static void stopServers() {
        SERVER_1.stop(0);
        SERVER_2.stop(0);
    }

    @BeforeEach
    void resetCounters() {
        SERVER_1_HITS.set(0);
        SERVER_2_HITS.set(0);
        SERVER_1_URIS.clear();
        SERVER_2_URIS.clear();
    }

    @Test
    void fourConsecutiveRequestsAlternateEvenlyAcrossBothInstancesPreservingPathAndQuery() {
        List<String> responses = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String body = restClient.get()
                    .uri("http://inventory-service/items?category=books&sort=asc")
                    .retrieve()
                    .body(String.class);
            responses.add(body);
        }

        assertEquals(List.of("backend-1", "backend-2", "backend-1", "backend-2"), responses);
        assertEquals(2, SERVER_1_HITS.get());
        assertEquals(2, SERVER_2_HITS.get());

        assertEquals(List.of("/items?category=books&sort=asc", "/items?category=books&sort=asc"), SERVER_1_URIS);
        assertEquals(List.of("/items?category=books&sort=asc", "/items?category=books&sort=asc"), SERVER_2_URIS);
    }

    @Test
    void rewriteUriPreservesEncodedQueryParametersWithoutDoubleEncoding() {
        URI original = URI.create("http://inventory-service/items/42?q=spring%20boot&active=true");
        URI target = URI.create("http://localhost:18081");

        URI rewritten = RoundRobinLoadBalancerInterceptor.rewriteUri(original, target);

        assertEquals("http://localhost:18081/items/42?q=spring%20boot&active=true", rewritten.toString());
    }

    private static HttpServer startServer(
            String responseBody,
            AtomicInteger hitCounter,
            List<String> recordedUris) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/items", exchange -> respond(exchange, responseBody, hitCounter, recordedUris));
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start test HttpServer", ex);
        }
    }

    private static void respond(
            HttpExchange exchange,
            String responseBody,
            AtomicInteger hitCounter,
            List<String> recordedUris) throws IOException {
        hitCounter.incrementAndGet();
        recordedUris.add(exchange.getRequestURI().toString());
        byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
