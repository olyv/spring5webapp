package com.example.openapi;

import java.math.BigDecimal;

/**
 * Immutable catalog item returned by {@link CatalogController}.
 */
public record CatalogItem(Long id, String sku, String name, BigDecimal price) {
}
