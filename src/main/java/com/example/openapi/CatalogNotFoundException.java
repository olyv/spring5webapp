package com.example.openapi;

/**
 * Thrown when a requested catalog item ID does not exist.
 */
public class CatalogNotFoundException extends RuntimeException {

    private final Long id;

    public CatalogNotFoundException(Long id) {
        super("Catalog item not found: " + id);
        this.id = id;
    }

    public Long getId() {
        return id;
    }
}
