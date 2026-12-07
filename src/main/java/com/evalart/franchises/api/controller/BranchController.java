package com.evalart.franchises.api.controller;

import static com.evalart.franchises.api.controller.Routes.*;

import com.evalart.franchises.api.controller.ProblemResponses.BadRequest;
import com.evalart.franchises.api.controller.ProblemResponses.Conflict;
import com.evalart.franchises.api.controller.ProblemResponses.NotFound;
import com.evalart.franchises.api.dto.BranchDetailResponse;
import com.evalart.franchises.api.dto.BranchRequest;
import com.evalart.franchises.api.dto.BranchResponse;
import com.evalart.franchises.api.mapper.BranchMapper;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.service.BranchService;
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
@Tag(name = "Branches", description = "Manage the branches of a franchise. Spanish routes use /sucursales, English routes use /branches")
public class BranchController {

    private static final String FRANCHISE_ID_EXAMPLE = "665f1c2e8b3a4d0012a1b2c3";
    private static final String BRANCH_ID_EXAMPLE = "665f1d7a8b3a4d0012a1b2c4";

    private final BranchService branchService;

    public BranchController(BranchService branchService) {
        this.branchService = branchService;
    }

    @GetMapping({BRANCHES_ES, BRANCHES_EN})
    @Operation(summary = "List branches", description = "Returns the active branches of the franchise ordered by Spanish name")
    @ApiResponse(responseCode = "200", description = "Active branches",
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = BranchResponse.class))))
    @NotFound
    public Flux<BranchResponse> list(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(hidden = true) Language language) {
        return branchService.findAll(franchiseId).map(branch -> BranchMapper.toResponse(branch, language));
    }

    @PostMapping({BRANCHES_ES, BRANCHES_EN})
    @Operation(summary = "Add a branch to a franchise", description = "Creates a branch. Names are unique among the active branches of the franchise, per language")
    @ApiResponse(responseCode = "201", description = "Branch created; Location points to the new resource")
    @BadRequest
    @NotFound
    @Conflict
    public Mono<ResponseEntity<BranchResponse>> create(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Valid @RequestBody BranchRequest request,
            @Parameter(hidden = true) Language language,
            ServerHttpRequest httpRequest) {
        return branchService.create(franchiseId, request.names())
                .map(branch -> ResponseEntity.created(Locations.ofCreated(httpRequest, branch.id()))
                        .body(BranchMapper.toResponse(branch, language)));
    }

    @GetMapping({BRANCH_ES, BRANCH_EN})
    @Operation(summary = "Get a branch", description = "Returns the branch with its active products")
    @ApiResponse(responseCode = "200", description = "Branch found")
    @NotFound
    public Mono<BranchDetailResponse> get(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(hidden = true) Language language) {
        return branchService.findDetail(franchiseId, branchId).map(detail -> BranchMapper.toDetailResponse(detail, language));
    }

    @PatchMapping({BRANCH_ES, BRANCH_EN})
    @Operation(summary = "Update branch names", description = "Replaces the Spanish and English names. Omitting en_name clears the English name")
    @ApiResponse(responseCode = "200", description = "Branch updated")
    @BadRequest
    @NotFound
    @Conflict
    public Mono<BranchResponse> update(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Valid @RequestBody BranchRequest request,
            @Parameter(hidden = true) Language language) {
        return branchService.rename(franchiseId, branchId, request.names()).map(branch -> BranchMapper.toResponse(branch, language));
    }

    @DeleteMapping({BRANCH_ES, BRANCH_EN})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a branch", description = "Soft deletes the branch together with its active products")
    @ApiResponse(responseCode = "204", description = "Branch deleted")
    @NotFound
    public Mono<Void> delete(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId) {
        return branchService.delete(franchiseId, branchId);
    }

    @PostMapping({BRANCH_ES + "/restaurar", BRANCH_EN + "/restore"})
    @Operation(summary = "Restore a branch", description = "Restores a deleted branch and the products deleted with it. The franchise must be active")
    @ApiResponse(responseCode = "200", description = "Branch restored")
    @NotFound
    @Conflict
    public Mono<BranchResponse> restore(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(description = "Branch identifier", example = BRANCH_ID_EXAMPLE) @PathVariable String branchId,
            @Parameter(hidden = true) Language language) {
        return branchService.restore(franchiseId, branchId).map(branch -> BranchMapper.toResponse(branch, language));
    }
}
