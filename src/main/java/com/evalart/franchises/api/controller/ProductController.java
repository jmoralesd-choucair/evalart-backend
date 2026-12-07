package com.evalart.franchises.api.controller;

import static com.evalart.franchises.api.controller.Routes.*;

import com.evalart.franchises.api.controller.ProblemResponses.BadRequest;
import com.evalart.franchises.api.controller.ProblemResponses.Conflict;
import com.evalart.franchises.api.controller.ProblemResponses.NotFound;
import com.evalart.franchises.api.dto.ProductCreateRequest;
import com.evalart.franchises.api.dto.ProductRenameRequest;
import com.evalart.franchises.api.dto.ProductResponse;
import com.evalart.franchises.api.dto.StockMovementRequest;
import com.evalart.franchises.api.dto.StockRequest;
import com.evalart.franchises.api.mapper.ProductMapper;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@Tag(name = "Products", description = "Manage the products of a branch. Spanish routes use /productos, English routes use /products")
public class ProductController {

    private static final String FRANCHISE_ID_EXAMPLE = "665f1c2e8b3a4d0012a1b2c3";
    private static final String BRANCH_ID_EXAMPLE = "665f1d7a8b3a4d0012a1b2c4";
    private static final String PRODUCT_ID_EXAMPLE = "665f1e5b8b3a4d0012a1b2c5";

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping({PRODUCTS_ES, PRODUCTS_EN})
    @Operation(summary = "List products", description = "Returns the active products of the branch ordered by Spanish name")
    @ApiResponse(responseCode = "200", description = "Active products",
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = ProductResponse.class))))
    @NotFound
    public Flux<ProductResponse> list(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(hidden = true) Language language) {
        return productService.findAll(franchiseId, branchId).map(product -> ProductMapper.toResponse(product, language));
    }

    @PostMapping({PRODUCTS_ES, PRODUCTS_EN})
    @Operation(summary = "Add a product to a branch", description = "Creates a product. Names are unique among the active products of the branch, per language. Stock defaults to 0")
    @ApiResponse(responseCode = "201", description = "Product created; Location points to the new resource")
    @BadRequest
    @NotFound
    @Conflict
    public Mono<ResponseEntity<ProductResponse>> create(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Valid @RequestBody ProductCreateRequest request,
            @Parameter(hidden = true) Language language,
            ServerHttpRequest httpRequest) {
        return productService.create(franchiseId, branchId, request.names(), request.stockOrDefault())
                .map(product -> ResponseEntity.created(Locations.ofCreated(httpRequest, product.id()))
                        .body(ProductMapper.toResponse(product, language)));
    }

    @GetMapping({PRODUCT_ES, PRODUCT_EN})
    @Operation(summary = "Get a product", description = "Returns a single active product")
    @ApiResponse(responseCode = "200", description = "Product found")
    @NotFound
    public Mono<ResponseEntity<ProductResponse>> get(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(description = "Product identifier", example = PRODUCT_ID_EXAMPLE) @PathVariable String productId,
            @Parameter(hidden = true) Language language) {
        return productService.findActiveById(franchiseId, branchId, productId)
                .map(product -> withEtag(product, language));
    }

    @PatchMapping({PRODUCT_ES, PRODUCT_EN})
    @Operation(summary = "Update product names", description = "Replaces the Spanish and English names. Omitting en_name clears the English name")
    @ApiResponse(responseCode = "200", description = "Product updated")
    @BadRequest
    @NotFound
    @Conflict
    public Mono<ResponseEntity<ProductResponse>> update(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(description = "Product identifier", example = PRODUCT_ID_EXAMPLE) @PathVariable String productId,
            @Valid @RequestBody ProductRenameRequest request,
            @Parameter(hidden = true) Language language) {
        return productService.rename(franchiseId, branchId, productId, request.names())
                .map(product -> withEtag(product, language));
    }

    @PatchMapping({PRODUCT_ES + "/stock", PRODUCT_EN + "/stock"})
    @Operation(summary = "Set product stock",
            description = "Sets the stock to an absolute value (0 to 1000000). Without If-Match the write is atomic and the last write wins. "
                    + "With If-Match: \"<version>\" (the ETag returned by GET) the update only applies if nobody changed the product meanwhile; "
                    + "otherwise 409 with currentStock and currentVersion. For concurrent adjustments prefer the stock movements endpoint")
    @ApiResponse(responseCode = "200", description = "Stock updated; the new ETag is returned")
    @BadRequest
    @NotFound
    @Conflict
    public Mono<ResponseEntity<ProductResponse>> updateStock(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(description = "Product identifier", example = PRODUCT_ID_EXAMPLE) @PathVariable String productId,
            @Parameter(description = "ETag of the version the client last read", example = "\"3\"")
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody StockRequest request,
            @Parameter(hidden = true) Language language) {
        return productService.updateStock(franchiseId, branchId, productId, request.stock(), ExpectedVersion.parse(ifMatch))
                .map(product -> withEtag(product, language));
    }

    @PostMapping({PRODUCT_ES + "/stock/movimientos", PRODUCT_EN + "/stock/movements"})
    @Operation(summary = "Move product stock",
            description = "Adds (positive delta) or removes (negative delta) units atomically. Stock never goes below 0 nor above 1000000, even with concurrent users: "
                    + "a movement that would break the limits is rejected with 409 including available and requested")
    @ApiResponse(responseCode = "200", description = "Movement applied; the new stock and ETag are returned")
    @BadRequest
    @NotFound
    @Conflict
    public Mono<ResponseEntity<ProductResponse>> moveStock(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(description = "Product identifier", example = PRODUCT_ID_EXAMPLE) @PathVariable String productId,
            @Valid @RequestBody StockMovementRequest request,
            @Parameter(hidden = true) Language language) {
        return productService.moveStock(franchiseId, branchId, productId, request.delta())
                .map(product -> withEtag(product, language));
    }

    @DeleteMapping({PRODUCT_ES, PRODUCT_EN})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a product", description = "Soft deletes the product")
    @ApiResponse(responseCode = "204", description = "Product deleted")
    @NotFound
    public Mono<Void> delete(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(description = "Product identifier", example = PRODUCT_ID_EXAMPLE) @PathVariable String productId) {
        return productService.delete(franchiseId, branchId, productId);
    }

    @PostMapping({PRODUCT_ES + "/restaurar", PRODUCT_EN + "/restore"})
    @Operation(summary = "Restore a product", description = "Restores a deleted product. Its branch and franchise must be active")
    @ApiResponse(responseCode = "200", description = "Product restored")
    @NotFound
    @Conflict
    public Mono<ProductResponse> restore(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(description = "Product identifier", example = PRODUCT_ID_EXAMPLE) @PathVariable String productId,
            @Parameter(hidden = true) Language language) {
        return productService.restore(franchiseId, branchId, productId)
                .map(product -> ProductMapper.toResponse(product, language));
    }

    private static ResponseEntity<ProductResponse> withEtag(Product product, Language language) {
        return ResponseEntity.ok().eTag("\"" + product.version() + "\"").body(ProductMapper.toResponse(product, language));
    }
}
