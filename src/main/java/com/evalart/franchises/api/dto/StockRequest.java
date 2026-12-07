package com.evalart.franchises.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "New stock level for a product")
public record StockRequest(
        @Schema(description = "Units in stock", example = "40", requiredMode = Schema.RequiredMode.REQUIRED,
                minimum = "0", maximum = "1000000")
        @NotNull(message = "validation.stock.required")
        @Min(value = 0, message = "validation.stock.range")
        @Max(value = 1_000_000, message = "validation.stock.range")
        Integer stock) {
}
