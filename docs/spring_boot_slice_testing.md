# Spring Boot Slice Testing (`@WebMvcTest` and `@DataJpaTest`)

The `com.example.slice` package demonstrates how to test the web and persistence layers independently using Spring Boot 3.4 **test slices** instead of booting the entire application context with `@SpringBootTest`.

## 1. What Is Slice Testing?

`@SpringBootTest` starts the full `ApplicationContext` (web layer, services, repositories, JPA/JDBC, HikariCP, etc.). **Slice tests** load only the auto-configurations and beans relevant to a single architectural layer, making tests faster and forcing clean layer boundaries:

| Annotation | Loaded Layer | Typical Collaborators | Excluded by Default |
| --- | --- | --- | --- |
| `@SpringBootTest` | Full application | Real beans across all layers | Nothing |
| `@WebMvcTest(OrderController.class)` | Spring MVC / Web | `MockMvc`, `ObjectMapper`, filters, `@ControllerAdvice` | `@Service`, `@Repository`, `DataSource`, JPA |
| `@DataJpaTest` | Spring Data JPA / DB | `TestEntityManager`, `@Repository`, Hibernate, embedded H2 | `@RestController`, `@Service`, web server |

---

## 2. Web Layer Slice: `@WebMvcTest` (`OrderControllerSliceTest`)

`OrderControllerSliceTest` tests `OrderController` (`GET /orders` and `POST /orders`) without starting H2, Hibernate, or `OrderService`:

* **`@WebMvcTest(OrderController.class)`**: Restricts MVC scanning to `OrderController` and auto-configures `MockMvc` and Jackson's `ObjectMapper`.
* **`@MockitoBean` (`org.springframework.test.context.bean.override.mockito.MockitoBean`)**: Spring Boot 3.4's replacement for `@MockBean`. Because `@WebMvcTest` does not scan `@Service` beans, `OrderController`'s `OrderService` dependency is satisfied with a Mockito mock.
* **What it verifies:**
  * `GET /orders?email=   ` returns `400 Bad Request` and `verifyNoInteractions(orderService)` confirms validation stops at the controller.
  * `GET /orders?email=alice@example.com&status=PAID` stubs `orderService.findOrders(...)`, returns `200 OK`, and verifies the JSON array fields (`customerEmail`, `status`, `amount`).
  * `POST /orders` serializes `CreateOrderRequest` with `ObjectMapper`, stubs `orderService.createOrder(...)`, and verifies `201 Created` and the JSON response body.

---

## 3. Persistence Layer Slice: `@DataJpaTest` (`OrderRepositorySliceTest`)

`OrderRepositorySliceTest` tests `OrderRepository.findByCustomerEmailAndStatus(...)` against an embedded H2 database without loading controllers or services:

* **`@DataJpaTest`**: Configures `DataSource` (H2), Hibernate `EntityManagerFactory`, `TestEntityManager`, and Spring Data JPA repositories. Each test method runs inside a transaction that **rolls back automatically** when the test finishes.
* **`TestEntityManager`**: Used to insert test fixtures (`entityManager.persistAndFlush(...)`) independently of `OrderRepository`, ensuring the test verifies the repository query itself rather than `save()`.
* **What it verifies:** Persists three `Order` rows (matching email + status, different email + matching status, matching email + different status) and asserts `findByCustomerEmailAndStatus("alice@example.com", "PAID")` returns only the matching row.

---

## 4. Why `@EnableJpaRepositories` and `@EntityScan` Are Needed

In `OrderRepositorySliceTest`, the test class is annotated with:

```java
@DataJpaTest
@EnableJpaRepositories(basePackageClasses = OrderRepository.class)
@EntityScan(basePackageClasses = Order.class)
class OrderRepositorySliceTest {
```

### How Spring Boot Scans by Default

By default, Spring Boot anchors component, entity, and repository scanning (`AutoConfigurationPackages`) at the package of the `@SpringBootApplication` class (`com.example` in `Application.java`), scanning `com.example` and all subpackages.

### Why Explicit `@EnableJpaRepositories` and `@EntityScan` Matter

1. **Entities or repositories outside the `@SpringBootApplication` package:**
   In multi-module projects (or when JPA entities/repositories live in a separate package tree not under `@SpringBootApplication`), Spring Boot's default scan will not discover them. `@EntityScan` tells Hibernate/JPA where to find `@Entity` classes, and `@EnableJpaRepositories` tells Spring Data JPA where to scan for `JpaRepository` interfaces and generate their proxies.
2. **Scoping `@DataJpaTest` in a multi-package / multi-store codebase:**
   This repository contains both Spring Data JDBC (`com.example.environment.UserRepository` / `AppUserEntity`) and Spring Data JPA (`com.example.slice.OrderRepository` / `Order`) under `com.example`. Specifying `basePackageClasses = OrderRepository.class` and `basePackageClasses = Order.class` scopes JPA repository registration and entity scanning strictly to `com.example.slice` instead of scanning unrelated packages.

### Important Pitfall: Never Put `@EnableJpaRepositories` on `@SpringBootApplication`

`@WebMvcTest` still loads `Application.java` (`@SpringBootApplication`) as its `@SpringBootConfiguration`. If you place `@EnableJpaRepositories` directly on `Application.java`:

* `@WebMvcTest` will trigger JPA repository registration even though `@WebMvcTest` disables `DataSource` and `HibernateJpaAutoConfiguration`.
* Startup will fail with `NoSuchBeanDefinitionException` (missing `entityManagerFactory`).

**Best practice:** Keep `Application.java` free of `@EnableJpaRepositories` / `@EntityScan`—place them either on a dedicated `@Configuration` class (excluded by `@WebMvcTest`) or directly on `@DataJpaTest` test classes as done in `OrderRepositorySliceTest`.
