package com.evalart.franchises.api.dto;

import com.evalart.franchises.i18n.TranslatedName;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Names of a franchise. Used to create it and to replace its names (PATCH)")
public record FranchiseRequest(
        @Schema(description = "Name in Spanish, the base and fallback language", example = "Hamburguesas El Corral",
                requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100)
        @JsonProperty("es_name")
        @NotBlank(message = "validation.es-name.required")
        @Size(max = 100, message = "validation.name.too-long")
        String esName,

        @Schema(description = "Name in English. When omitted, English requests fall back to the Spanish name",
                example = "El Corral Burgers", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true, maxLength = 100)
        @JsonProperty("en_name")
        @Size(max = 100, message = "validation.name.too-long")
        String enName) {

    public TranslatedName names() {
        return TranslatedName.of(esName, enName);
    }
}
