package com.example.openapi;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/**
 * Immutable catalog item returned by {@link CatalogController}.
 */
@Schema(description = "Catalog item returned by the API")
public record CatalogItem(
        @Schema(description = "Unique identifier", example = "42")
        Long id,
        @Schema(description = "Stock keeping unit", example = "KB-MECH-01")
        String sku,
        @Schema(description = "Display name", example = "Mechanical Keyboard")
        String name,
        @Schema(description = "Unit price in USD", example = "129.99")
        BigDecimal price
) {
}
