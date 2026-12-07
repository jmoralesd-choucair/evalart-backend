package com.evalart.franchises.api.dto;

import com.evalart.franchises.i18n.TranslatedName;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Data to add a product to a branch")
public record ProductCreateRequest(
        @Schema(description = "Name in Spanish, the base and fallback language", example = "Hamburguesa Clásica",
                requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100)
        @JsonProperty("es_name")
        @NotBlank(message = "validation.es-name.required")
        @Size(max = 100, message = "validation.name.too-long")
        String esName,

        @Schema(description = "Name in English. When omitted, English requests fall back to the Spanish name",
                example = "Classic Burger", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true, maxLength = 100)
        @JsonProperty("en_name")
        @Size(max = 100, message = "validation.name.too-long")
        String enName,

        @Schema(description = "Units in stock. Defaults to 0 when omitted", example = "25", defaultValue = "0",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED, minimum = "0", maximum = "1000000")
        @Min(value = 0, message = "validation.stock.range")
        @Max(value = 1_000_000, message = "validation.stock.range")
        Integer stock) {

    public TranslatedName names() {
        return TranslatedName.of(esName, enName);
    }

    public int stockOrDefault() {
        return stock == null ? 0 : stock;
    }
}
