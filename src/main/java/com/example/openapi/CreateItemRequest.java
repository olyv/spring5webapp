package com.example.openapi;

import java.math.BigDecimal;

/**
 * Request payload for creating a new {@link CatalogItem}.
 */
public record CreateItemRequest(String sku, String name, BigDecimal price) {
}
