package com.evalart.franchises.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "A change on a franchise, branch or product, pushed as the data of a Server-Sent Event. "
        + "The SSE `id` is the eventId and the SSE `event` name is the action")
public record ChangeEventResponse(
        @Schema(description = "Unique event identifier; clients can use it to discard duplicates", example = "7c9e6679-7425-40de-944b-e07fc1f90ae7") String eventId,
        @Schema(description = "Instant the change happened (UTC)", example = "2026-01-16T09:00:00Z") Instant occurredAt,
        @Schema(description = "What happened", example = "UPDATE", allowableValues = {"CREATE", "UPDATE", "DELETE", "RESTORE"}) String action,
        @Schema(description = "Kind of entity that changed", example = "Product", allowableValues = {"Franchise", "Branch", "Product"}) String entityType,
        @Schema(description = "Identifier of the entity that changed", example = "665f1e5b8b3a4d0012a1b2c5") String entityId,
        @Schema(description = "Franchise the entity belongs to (its own id for franchises)", example = "665f1c2e8b3a4d0012a1b2c3") String franchiseId,
        @Schema(description = "Branch the entity belongs to (its own id for branches, null for franchises)", example = "665f1d7a8b3a4d0012a1b2c4", nullable = true) String branchId,
        @Schema(description = "Name resolved in the route language, falling back to Spanish", example = "Classic Burger") String name,
        @Schema(description = "Name in Spanish", example = "Hamburguesa Clásica") @JsonProperty("es_name") String esName,
        @Schema(description = "Name in English, null when not translated", example = "Classic Burger", nullable = true) @JsonProperty("en_name") String enName,
        @Schema(description = "Stock after the change; only present for products", example = "25", nullable = true) Integer stock) {
}
