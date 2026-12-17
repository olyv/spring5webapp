package com.example.openapi;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory REST controller for catalog items at {@code /api/v1/catalog/items}.
 */
@Tag(name = "Catalog requests")
@RestController
@RequestMapping("/api/v1/catalog/items")
public class CatalogController {

    private final ConcurrentHashMap<Long, CatalogItem> items = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(0);

    @Operation(summary = "Finds the catalog item",
            description = "Finds the catalog item")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Item was found"
            ),
            @ApiResponse(responseCode = "404",
                    description = "Item was not found in the catalog",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)
                    )
            )
    })
    @GetMapping("/{id}")
    public ResponseEntity<CatalogItem> getItem(@PathVariable @Parameter Long id) {
        CatalogItem item = items.get(id);
        if (item == null) {
            throw new CatalogNotFoundException(id);
        }
        return ResponseEntity.ok(item);
    }

    @Operation(summary = "Creates a new catalog item",
            description = "Creates a new catalog item, request body is validated")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Item successfully created",
                    headers = @Header(
                            name = "Location",
                            description = "URI of the newly created catalog item",
                            schema = @Schema(type = "string", format = "uri")
                    )
            ),
            @ApiResponse(responseCode = "400",
                    description = "Invalid item payload",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)
                    )
            )
    })
    @PostMapping
    public ResponseEntity<CatalogItem> createItem(@RequestBody @Valid CreateItemRequest request) {
        long newId = idSequence.incrementAndGet();
        var item = new CatalogItem(newId, request.sku(), request.name(), request.price());
        items.put(newId, item);
        var uri = ServletUriComponentsBuilder.fromUriString("/api/v1/catalog/items/" + newId).build();
        return ResponseEntity.created(uri.toUri())
                .body(item);
    }

    @Operation(summary = "Deletes the catalog item",
            description = "Deletes the catalog item")
    @ApiResponses({
            @ApiResponse(responseCode = "204",
                    description = "Item successfully deleted"
            ),
            @ApiResponse(responseCode = "404",
                    description = "Item was not found and couldn't be deleted",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)
                    )
            )
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteItem(@PathVariable @Parameter Long id) {
        if (items.remove(id) == null) {
            throw new CatalogNotFoundException(id);
        }
        return ResponseEntity.noContent().build();
    }
}
