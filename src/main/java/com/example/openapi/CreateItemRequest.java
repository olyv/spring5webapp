package com.example.openapi;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request payload for creating a new {@link CatalogItem}.
 */
public record CreateItemRequest(
        @NotBlank
        @Size(min = 3, max = 50)
        @Schema(description = "Stock keeping unit", example = "KB-MECH-01")
        String sku,
        @NotBlank
        @Size(min = 3, max = 200)
        @Schema(description = "Display name", example = "Mechanical Keyboard")
        String name,
        @Positive
        @NotNull
        @Schema(description = "Item price", example = "115.35")
        BigDecimal price) {
}
