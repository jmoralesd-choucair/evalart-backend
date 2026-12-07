package com.evalart.franchises.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "A franchise with its active branches and their products")
public record FranchiseDetailResponse(
        @Schema(description = "Franchise identifier", example = "665f1c2e8b3a4d0012a1b2c3") String id,
        @Schema(description = "Name resolved in the request language, falling back to Spanish", example = "El Corral Burgers") String name,
        @Schema(description = "Name in Spanish", example = "Hamburguesas El Corral") @JsonProperty("es_name") String esName,
        @Schema(description = "Name in English, null when not translated", example = "El Corral Burgers", nullable = true)
        @JsonProperty("en_name") String enName,
        @Schema(description = "Creation instant (UTC)", example = "2026-01-15T14:30:00Z") Instant createdAt,
        @Schema(description = "Last update instant (UTC)", example = "2026-01-16T09:00:00Z") Instant updatedAt,
        @Schema(description = "Active branches of the franchise, ordered by Spanish name") List<BranchDetailResponse> branches) {
}
