package com.evalart.franchises.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "A branch with its active products")
public record BranchDetailResponse(
        @Schema(description = "Branch identifier", example = "665f1d7a8b3a4d0012a1b2c4") String id,
        @Schema(description = "Franchise the branch belongs to", example = "665f1c2e8b3a4d0012a1b2c3") String franchiseId,
        @Schema(description = "Name resolved in the request language, falling back to Spanish", example = "Downtown Branch") String name,
        @Schema(description = "Name in Spanish", example = "Sucursal Centro") @JsonProperty("es_name") String esName,
        @Schema(description = "Name in English, null when not translated", example = "Downtown Branch", nullable = true)
        @JsonProperty("en_name") String enName,
        @Schema(description = "Creation instant (UTC)", example = "2026-01-15T14:35:00Z") Instant createdAt,
        @Schema(description = "Last update instant (UTC)", example = "2026-01-16T09:00:00Z") Instant updatedAt,
        @Schema(description = "Active products of the branch, ordered by Spanish name") List<ProductResponse> products) {
}
