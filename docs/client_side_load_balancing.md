# Plain-Spring Client-Side Load Balancing with `RestClient`

The `com.example.loadbalancer` package demonstrates how to implement client-side round-robin load balancing in plain Spring Boot 3 (**without Spring Cloud LoadBalancer or an external service registry**) using `@ConfigurationProperties`, `ClientHttpRequestInterceptor`, `HttpRequestWrapper`, and `RestClient`.

## 1. Instance Registry (`application.yml` + `@ConfigurationProperties`)

`src/main/resources/application.yml` defines a map of logical service names to concrete backend base URLs under `app.loadbalancer.services`:

```yaml
app:
  loadbalancer:
    services:
      inventory-service:
        - http://localhost:18081
        - http://localhost:18082
```

* **`LoadBalancerProperties`**: Annotated with `@ConfigurationProperties(prefix = "app.loadbalancer")` and bound as an immutable Java 21 `record` (`Map<String, List<URI>> services`).
* Keeping only `org.springframework:spring-web` on the classpath (without `spring-boot-starter-web` / Tomcat) provides `RestClient` and `ClientHttpRequestInterceptor` while keeping the application a non-web context (`WebApplicationType.NONE`).

## 2. Round-Robin `ClientHttpRequestInterceptor` & `HttpRequestWrapper`

`RoundRobinLoadBalancerInterceptor` intercepts every outbound request sent through the configured `RestClient`:

1. **Service lookup:** Inspects `request.getURI().getHost()` (e.g., `inventory-service` from `http://inventory-service/items`). If the host is not configured in `LoadBalancerProperties`, the request passes through unmodified.
2. **Thread-safe round-robin selection:** Maintains a `ConcurrentHashMap<String, AtomicInteger>` of per-service counters. Calling `Math.floorMod(counter.getAndIncrement(), instances.size())` cycles evenly through the instance list across concurrent threads and remains safe even if the `AtomicInteger` wraps past `Integer.MAX_VALUE`.
3. **URI rewriting via `HttpRequestWrapper`:** Uses `UriComponentsBuilder.fromUri(originalUri)` to replace only `.scheme(...)`, `.host(...)`, and `.port(...)` from the selected instance, calling `.build(true).toUri()` so the original path and already-encoded query parameters are preserved without double-encoding. Wrapping the `HttpRequest` in `HttpRequestWrapper` overrides `getURI()` while keeping headers, HTTP method, and body intact.

## 3. `RestClient` Configuration & Integration Test

* **`LoadBalancerConfiguration`**: Enables `LoadBalancerProperties`, registers `RoundRobinLoadBalancerInterceptor`, and builds the `RestClient` bean via `RestClient.Builder` (falling back to `RestClient::builder`) with the interceptor attached.
* **`RoundRobinLoadBalancerIntegrationTest`**: Uses `@SpringBootTest` with two lightweight `com.sun.net.httpserver.HttpServer` instances bound to ephemeral `localhost` ports (`@DynamicPropertySource` overrides `app.loadbalancer.services.inventory-service[0..1]`). Sending 4 consecutive `GET http://inventory-service/items?category=books&sort=asc` requests verifies:
  * Responses alternate evenly (`backend-1`, `backend-2`, `backend-1`, `backend-2`).
  * Each backend receives 2 requests.
  * Both the `/items` path and `category=books&sort=asc` query string arrive intact on each server.
