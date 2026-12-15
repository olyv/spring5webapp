package com.example.openapi;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory REST controller for catalog items at {@code /api/v1/catalog/items}.
 */
@RestController
@RequestMapping("/api/v1/catalog/items")
public class CatalogController {

    private final ConcurrentHashMap<Long, CatalogItem> items = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(0);

    @GetMapping("/{id}")
    public ResponseEntity<CatalogItem> getItem(@PathVariable Long id) {
        CatalogItem item = items.get(id);
        if (item == null) {
            throw new CatalogNotFoundException(id);
        }
        return ResponseEntity.ok(item);
    }

    @PostMapping
    public ResponseEntity<CatalogItem> createItem(@RequestBody(required = false) CreateItemRequest request) {
        if (request == null
                || request.sku().isBlank()
                || request.name().isBlank()
                || request.price() == null
                || request.price().compareTo(BigDecimal.ZERO) <= 0) {
            throw  new IllegalArgumentException();
        }
        long newId = idSequence.incrementAndGet();
        var item = new CatalogItem(newId, request.sku(), request.name(), request.price());
        items.put(newId, item);
        var uri = ServletUriComponentsBuilder.fromUriString("/api/v1/catalog/items/" + newId).build();
        return ResponseEntity.created(uri.toUri())
                .body(item);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteItem(@PathVariable Long id) {
        if (items.remove(id) == null) {
            throw new CatalogNotFoundException(id);
        }
        return ResponseEntity.noContent().build();
    }
}
