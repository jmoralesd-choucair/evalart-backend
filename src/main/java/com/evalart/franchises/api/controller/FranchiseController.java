package com.evalart.franchises.api.controller;

import static com.evalart.franchises.api.controller.Routes.*;

import com.evalart.franchises.api.controller.ProblemResponses.BadRequest;
import com.evalart.franchises.api.controller.ProblemResponses.Conflict;
import com.evalart.franchises.api.controller.ProblemResponses.NotFound;
import com.evalart.franchises.api.dto.FranchiseDetailResponse;
import com.evalart.franchises.api.dto.FranchiseRequest;
import com.evalart.franchises.api.dto.FranchiseResponse;
import com.evalart.franchises.api.dto.TopStockProductResponse;
import com.evalart.franchises.api.mapper.FranchiseMapper;
import com.evalart.franchises.api.mapper.ProductMapper;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@Tag(name = "Franchises", description = "Manage franchises. Spanish routes live under /api/v1/es/franquicias, English routes under /api/v1/en/franchises")
public class FranchiseController {

    private static final String FRANCHISE_ID_EXAMPLE = "665f1c2e8b3a4d0012a1b2c3";

    private final FranchiseService franchiseService;
    private final ProductService productService;

    public FranchiseController(FranchiseService franchiseService, ProductService productService) {
        this.franchiseService = franchiseService;
        this.productService = productService;
    }

    @GetMapping({FRANCHISES_ES, FRANCHISES_EN})
    @Operation(summary = "List franchises", description = "Returns the active franchises ordered by Spanish name")
    @ApiResponse(responseCode = "200", description = "Active franchises",
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = FranchiseResponse.class))))
    public Flux<FranchiseResponse> list(@Parameter(hidden = true) Language language) {
        return franchiseService.findAll().map(franchise -> FranchiseMapper.toResponse(franchise, language));
    }

    @PostMapping({FRANCHISES_ES, FRANCHISES_EN})
    @Operation(summary = "Create a franchise", description = "Creates a franchise. The Spanish name is required and unique among active franchises; the English name is optional and, when given, also unique")
    @ApiResponse(responseCode = "201", description = "Franchise created; Location points to the new resource")
    @BadRequest
    @Conflict
    public Mono<ResponseEntity<FranchiseResponse>> create(
            @Valid @RequestBody FranchiseRequest request,
            @Parameter(hidden = true) Language language,
            ServerHttpRequest httpRequest) {
        return franchiseService.create(request.names())
                .map(franchise -> ResponseEntity.created(Locations.ofCreated(httpRequest, franchise.id()))
                        .body(FranchiseMapper.toResponse(franchise, language)));
    }

    @GetMapping({FRANCHISE_ES, FRANCHISE_EN})
    @Operation(summary = "Get a franchise", description = "Returns the franchise with its active branches and their active products")
    @ApiResponse(responseCode = "200", description = "Franchise found")
    @NotFound
    public Mono<FranchiseDetailResponse> get(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(hidden = true) Language language) {
        return franchiseService.findDetail(franchiseId).map(detail -> FranchiseMapper.toDetailResponse(detail, language));
    }

    @PatchMapping({FRANCHISE_ES, FRANCHISE_EN})
    @Operation(summary = "Update franchise names", description = "Replaces the Spanish and English names. Omitting en_name clears the English name")
    @ApiResponse(responseCode = "200", description = "Franchise updated")
    @BadRequest
    @NotFound
    @Conflict
    public Mono<FranchiseResponse> update(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Valid @RequestBody FranchiseRequest request,
            @Parameter(hidden = true) Language language) {
        return franchiseService.rename(franchiseId, request.names())
                .map(franchise -> FranchiseMapper.toResponse(franchise, language));
    }

    @DeleteMapping({FRANCHISE_ES, FRANCHISE_EN})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a franchise", description = "Soft deletes the franchise together with its active branches and products. Records are purged automatically after the retention period")
    @ApiResponse(responseCode = "204", description = "Franchise deleted")
    @NotFound
    public Mono<Void> delete(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId) {
        return franchiseService.delete(franchiseId);
    }

    @PostMapping({FRANCHISE_ES + "/restaurar", FRANCHISE_EN + "/restore"})
    @Operation(summary = "Restore a franchise", description = "Restores a deleted franchise and the branches and products deleted with it")
    @ApiResponse(responseCode = "200", description = "Franchise restored")
    @NotFound
    @Conflict
    public Mono<FranchiseResponse> restore(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(hidden = true) Language language) {
        return franchiseService.restore(franchiseId).map(franchise -> FranchiseMapper.toResponse(franchise, language));
    }

    @GetMapping({FRANCHISE_ES + "/productos-mayor-stock", FRANCHISE_EN + "/top-stock-products"})
    @Operation(summary = "Top stock product per branch",
            description = "For each branch with products, returns the product with the highest stock. Ties are broken by Spanish name ascending. Results are ordered by branch name")
    @ApiResponse(responseCode = "200", description = "One entry per branch that has products",
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = TopStockProductResponse.class))))
    @NotFound
    public Flux<TopStockProductResponse> topStockProducts(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(hidden = true) Language language) {
        return productService.findTopStockPerBranch(franchiseId)
                .map(top -> ProductMapper.toTopStockResponse(top, language));
    }
}
