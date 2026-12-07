package com.evalart.franchises.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "A product sold at a branch")
public record ProductResponse(
        @Schema(description = "Product identifier", example = "665f1e5b8b3a4d0012a1b2c5") String id,
        @Schema(description = "Branch the product belongs to", example = "665f1d7a8b3a4d0012a1b2c4") String branchId,
        @Schema(description = "Name resolved in the request language, falling back to Spanish", example = "Classic Burger") String name,
        @Schema(description = "Name in Spanish", example = "Hamburguesa Clásica") @JsonProperty("es_name") String esName,
        @Schema(description = "Name in English, null when not translated", example = "Classic Burger", nullable = true)
        @JsonProperty("en_name") String enName,
        @Schema(description = "Units in stock", example = "25", minimum = "0") int stock,
        @Schema(description = "Version used for optimistic locking; also sent as the ETag header", example = "3") Long version,
        @Schema(description = "Creation instant (UTC)", example = "2026-01-15T14:40:00Z") Instant createdAt,
        @Schema(description = "Last update instant (UTC)", example = "2026-01-16T09:00:00Z") Instant updatedAt) {
}
