package com.evalart.franchises.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The product with the highest stock in a branch")
public record TopStockProductResponse(
        @Schema(description = "Branch identifier", example = "665f1d7a8b3a4d0012a1b2c4") String branchId,
        @Schema(description = "Branch name resolved in the request language", example = "Downtown Branch") String branchName,
        @Schema(description = "Product identifier", example = "665f1e5b8b3a4d0012a1b2c5") String productId,
        @Schema(description = "Product name resolved in the request language", example = "Classic Burger") String productName,
        @Schema(description = "Units in stock", example = "25") int stock) {
}
