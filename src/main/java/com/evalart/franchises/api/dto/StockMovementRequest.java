package com.evalart.franchises.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Relative stock movement: negative to take units out, positive to add units")
public record StockMovementRequest(
        @Schema(description = "Units to add (positive) or remove (negative). Must not be 0", example = "-20",
                requiredMode = Schema.RequiredMode.REQUIRED, minimum = "-1000000", maximum = "1000000")
        @NotNull(message = "validation.delta.required")
        @Min(value = -1_000_000, message = "validation.delta.range")
        @Max(value = 1_000_000, message = "validation.delta.range")
        Integer delta) {

    @JsonIgnore
    @Schema(hidden = true)
    @jakarta.validation.constraints.AssertTrue(message = "validation.delta.range")
    public boolean isDeltaNonZero() {
        return delta == null || delta != 0;
    }
}
