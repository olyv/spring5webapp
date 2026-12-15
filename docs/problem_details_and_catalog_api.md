# RFC 7807 `ProblemDetail` & Catalog REST API (`com.example.openapi`)

The `com.example.openapi` package demonstrates RESTful resource design in Spring Boot 3.4 (Java 21) paired with standardized **RFC 7807 / RFC 9457** error responses using Spring's `ProblemDetail` and `@RestControllerAdvice`.

## 1. Error Handling with `ProblemDetail` (`CatalogExceptionHandler`)

### Why `ProblemDetail`?

Without a shared error format, different endpoints often invent ad-hoc JSON error shapes (`{"error": "..."}` vs `{"message": "..."}`). Spring Framework 6 / Spring Boot 3 natively supports **RFC 7807 (`application/problem+json`)** via `org.springframework.http.ProblemDetail`, which standardizes error payloads around well-known fields:

| Field | Purpose | Example in `CatalogExceptionHandler` |
| --- | --- | --- |
| `status` | HTTP status code | `404` / `400` |
| `title` | Short, human-readable summary of the problem type | `"item not found"` (or Spring's default status reason phrase) |
| `detail` | Human-readable explanation specific to this occurrence | `"Catalog item not found: 999"` |
| `instance` | URI of the request that triggered the error (populated by Spring MVC) | `"/api/v1/catalog/items/999"` |

Custom metadata can also be attached with `problemDetail.setProperty("key", value)`, which Jackson serializes as top-level JSON fields on the problem response.

### Scoped `@RestControllerAdvice`

`CatalogExceptionHandler` is annotated with:

```java
@RestControllerAdvice(basePackageClasses = CatalogController.class)
```

Using `basePackageClasses` scopes the advice to `com.example.openapi` so its `@ExceptionHandler` methods only intercept exceptions thrown from `CatalogController` (leaving other packages such as `com.example.idempotency` and `com.example.orders` unaffected).

When a handler returns `ProblemDetail`:

* `handleNotFound(CatalogNotFoundException ex)` creates `ProblemDetail.forStatus(HttpStatus.NOT_FOUND)`, sets `title` to `"item not found"` and `detail` to `ex.getMessage()`, and returns it.
* `handleBadRequest(IllegalArgumentException ex)` creates `ProblemDetail.forStatus(HttpStatus.BAD_REQUEST)` and sets `detail` to `ex.getMessage()`.
* Spring MVC automatically applies the HTTP status code from `ProblemDetail.getStatus()` to the HTTP response and serializes the body as `application/problem+json`:

```json
{
  "title": "item not found",
  "status": 404,
  "detail": "Catalog item not found: 999",
  "instance": "/api/v1/catalog/items/999"
}
```

## 2. Catalog REST API (`CatalogController`)

`CatalogController` is mapped to `/api/v1/catalog/items` and stores items in memory using thread-safe primitives (`ConcurrentHashMap<Long, CatalogItem>` and `AtomicLong`):

* **DTOs:** `CreateItemRequest(String sku, String name, BigDecimal price)` and `CatalogItem(Long id, String sku, String name, BigDecimal price)` are immutable Java 21 `record`s.
* **`GET /api/v1/catalog/items/{id}`:** Looks up `items.get(id)`. Returns `200 OK` with the `CatalogItem`, or throws `CatalogNotFoundException(id)` (`404` via `CatalogExceptionHandler`).
* **`POST /api/v1/catalog/items`:** Validates that the request is non-null with non-blank `sku`/`name` and positive `price` (throwing `IllegalArgumentException` -> `400 Bad Request` if invalid), generates an ID via `idSequence.incrementAndGet()`, stores the `CatalogItem`, and returns `201 Created` with a `Location` header (`/api/v1/catalog/items/{id}`) and the created item in the body.
* **`DELETE /api/v1/catalog/items/{id}`:** Atomically removes the entry with `items.remove(id)`. If `null` is returned (no item existed), throws `CatalogNotFoundException(id)` (`404`); otherwise returns `204 No Content`.

## 3. Web-Layer Slice Testing (`CatalogControllerTest`)

`CatalogControllerTest` uses `@WebMvcTest(CatalogController.class)` with autowired `MockMvc` and `ObjectMapper`:

* Because `CatalogExceptionHandler` is a `@RestControllerAdvice` in the same package, `@WebMvcTest` includes it automatically alongside `CatalogController` and Jackson—without starting JPA, JDBC, or unrelated beans.
* **Verified scenarios:**
  1. `postValidItemReturnsCreatedAndLocationHeader`: `POST` valid JSON returns `201 Created`, a matching `Location` header (`/api/v1/catalog/items/\d`), and the expected `CatalogItem` JSON fields.
  2. `getMissingItemReturns404ProblemDetail`: `GET .../999` returns `404 Not Found` with RFC 7807 `$.status`, `$.title`, and `$.detail` fields.
  3. `deleteItemReturns204NoContent`: Creates an item via `POST`, extracts `$.id`, and verifies `DELETE` returns `204 No Content`.
  4. `deleteNonExistingItemReturns404NotFound`: `DELETE .../777` returns `404 Not Found` with the `ProblemDetail` payload.
