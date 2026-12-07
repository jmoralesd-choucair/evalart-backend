package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.view.TrashService;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.service.BranchService;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.ProductService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Controller
@RequestMapping("/admin/trash")
class TrashAdminController {

    private static final String TRASH_URL = "/admin/trash";

    private final TrashService trash;
    private final FranchiseService franchises;
    private final BranchService branches;
    private final ProductService products;
    private final FlashMessages flash;

    TrashAdminController(TrashService trash, FranchiseService franchises, BranchService branches, ProductService products,
                         FlashMessages flash) {
        this.trash = trash;
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
        this.flash = flash;
    }

    @GetMapping
    Rendering list(Language language) {
        return Rendering.view("admin/trash").modelAttribute("rows", trash.list(language)).build();
    }

    @PostMapping("/franchises/{franchiseId}/restore")
    Mono<Rendering> restoreFranchise(@PathVariable String franchiseId, ServerWebExchange exchange) {
        return franchises.restore(franchiseId)
                .flatMap(restored -> flash.successThenRedirect(exchange, TRASH_URL, "admin.flash.restored", restored.esName()));
    }

    @PostMapping("/franchises/{franchiseId}/branches/{branchId}/restore")
    Mono<Rendering> restoreBranch(@PathVariable String franchiseId, @PathVariable String branchId, ServerWebExchange exchange) {
        return branches.restore(franchiseId, branchId)
                .flatMap(restored -> flash.successThenRedirect(exchange, TRASH_URL, "admin.flash.restored", restored.esName()));
    }

    @PostMapping("/franchises/{franchiseId}/branches/{branchId}/products/{productId}/restore")
    Mono<Rendering> restoreProduct(@PathVariable String franchiseId, @PathVariable String branchId,
                                   @PathVariable String productId, ServerWebExchange exchange) {
        return products.restore(franchiseId, branchId, productId)
                .flatMap(restored -> flash.successThenRedirect(exchange, TRASH_URL, "admin.flash.restored", restored.esName()));
    }
}
