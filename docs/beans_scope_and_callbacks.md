# Spring Bean Scopes: Singleton + Prototype

Understanding how Spring manages bean lifecycles prevents subtle state-sharing bugs when mixing different bean scopes.

## 1. Core Bean Scopes

* **`singleton` (Default):** Spring creates a single shared instance per `ApplicationContext` at startup and reuses it across all injection points.
* **`prototype`:** Spring creates and wires a brand-new instance every time the bean is requested from the container.

## 2. The Trap: Injecting a Prototype into a Singleton

If you inject a `prototype`-scoped bean directly into a `singleton` bean's constructor, the prototype effectively behaves like a singleton:

```java
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class PdfBuffer {
    // Holds mutable per-request state
}

@Service // Singleton by default
public class ReportService {
    private final PdfBuffer buffer;

    // Executed ONLY ONCE when ReportService is created at startup
    public ReportService(PdfBuffer buffer) {
        this.buffer = buffer;
    }

    public void generateReport() {
        // Every call reuses the exact same PdfBuffer instance!
    }
}
```

* **Why this happens:** Spring instantiates `ReportService` only once. During that single constructor call, it resolves `PdfBuffer` once and stores the reference in `this.buffer`. Subsequent method calls never ask the `ApplicationContext` for a new `PdfBuffer`.

## 3. The Solution: `ObjectProvider<T>`

To obtain a fresh `prototype` instance on demand, inject `ObjectProvider<T>` instead of the bean directly. `ObjectProvider` acts as a built-in factory handle:

```java
@Service
public class ReportService {
    private final ObjectProvider<PdfBuffer> bufferProvider;

    public ReportService(ObjectProvider<PdfBuffer> bufferProvider) {
        this.bufferProvider = bufferProvider;
    }

    public void generateReport() {
        // Fetches a brand-new PdfBuffer instance on every execution
        PdfBuffer freshBuffer = bufferProvider.getObject();
    }
}
```

* **How it works:** Calling `bufferProvider.getObject()` queries the `ApplicationContext` at runtime, triggering Spring to instantiate and return a new `prototype` bean for each call.

## 4. Lifecycle Caveat (`@PreDestroy`)

Spring manages the full lifecycle of `singleton` beans from creation to shutdown, but handles `prototype` beans differently:

* **Initialization runs:** Spring instantiates the `prototype` bean, injects its dependencies, and invokes `@PostConstruct`.
* **Destruction is skipped:** Once created, Spring hands the `prototype` instance over to the caller and **stops tracking it** (to prevent memory leaks from holding references to short-lived objects).
* **Key takeaway:** Spring **will not** call `@PreDestroy` on `prototype` beans when the `ApplicationContext` closes. Any resource cleanup (closing streams, deleting temp files) must be handled explicitly by your code.