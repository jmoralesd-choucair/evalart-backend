package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.form.MovementForm;
import com.evalart.franchises.admin.form.NamesForm;
import com.evalart.franchises.admin.form.ProductForm;
import com.evalart.franchises.admin.form.StockForm;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.service.BranchService;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.ProductService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Controller
@RequestMapping("/admin/franchises/{franchiseId}/branches/{branchId}/products")
class ProductAdminController {

    private final FranchiseService franchises;
    private final BranchService branches;
    private final ProductService products;
    private final FlashMessages flash;

    ProductAdminController(FranchiseService franchises, BranchService branches, ProductService products, FlashMessages flash) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
        this.flash = flash;
    }

    @GetMapping("/new")
    Rendering newForm(@PathVariable String franchiseId, @PathVariable String branchId) {
        return parents(Rendering.view("admin/products/form"), franchiseId, branchId)
                .modelAttribute("form", new ProductForm("", "", 0))
                .build();
    }

    @PostMapping
    Mono<Rendering> create(@PathVariable String franchiseId, @PathVariable String branchId, @ModelAttribute ProductForm form,
                           ServerWebExchange exchange) {
        return products.create(franchiseId, branchId, form.toNames(), form.initialStock())
                .flatMap(saved -> flash.successThenRedirect(exchange, branchUrl(franchiseId, branchId),
                        "admin.flash.created", saved.esName()));
    }

    @GetMapping("/{productId}/edit")
    Rendering editForm(@PathVariable String franchiseId, @PathVariable String branchId, @PathVariable String productId) {
        Mono<Product> product = products.findActiveById(franchiseId, branchId, productId);
        return parents(Rendering.view("admin/products/form"), franchiseId, branchId)
                .modelAttribute("product", product)
                .modelAttribute("form", product.map(NamesForm::of))
                .build();
    }

    @PostMapping("/{productId}/edit")
    Mono<Rendering> edit(@PathVariable String franchiseId, @PathVariable String branchId, @PathVariable String productId,
                         @ModelAttribute NamesForm form, ServerWebExchange exchange) {
        return products.rename(franchiseId, branchId, productId, form.toNames())
                .flatMap(saved -> flash.successThenRedirect(exchange, editUrl(franchiseId, branchId, productId),
                        "admin.flash.updated", saved.esName()));
    }

    @PostMapping("/{productId}/stock")
    Mono<Rendering> setStock(@PathVariable String franchiseId, @PathVariable String branchId, @PathVariable String productId,
                             @ModelAttribute StockForm form, ServerWebExchange exchange) {
        return products.updateStock(franchiseId, branchId, productId, form.validStock(), form.version())
                .flatMap(saved -> flash.successThenRedirect(exchange, editUrl(franchiseId, branchId, productId),
                        "admin.flash.stock-set", saved.esName(), saved.stock()));
    }

    @PostMapping("/{productId}/movements")
    Mono<Rendering> moveStock(@PathVariable String franchiseId, @PathVariable String branchId, @PathVariable String productId,
                              @ModelAttribute MovementForm form, ServerWebExchange exchange) {
        return products.moveStock(franchiseId, branchId, productId, form.validDelta())
                .flatMap(saved -> flash.successThenRedirect(exchange, editUrl(franchiseId, branchId, productId),
                        "admin.flash.stock-moved", saved.esName(), saved.stock()));
    }

    @GetMapping("/{productId}/delete")
    Rendering confirmDelete(@PathVariable String franchiseId, @PathVariable String branchId, @PathVariable String productId) {
        return parents(Rendering.view("admin/products/delete"), franchiseId, branchId)
                .modelAttribute("product", products.findActiveById(franchiseId, branchId, productId))
                .build();
    }

    @PostMapping("/{productId}/delete")
    Mono<Rendering> delete(@PathVariable String franchiseId, @PathVariable String branchId, @PathVariable String productId,
                           ServerWebExchange exchange) {
        return products.findActiveById(franchiseId, branchId, productId)
                .flatMap(product -> products.delete(franchiseId, branchId, productId)
                        .then(flash.successThenRedirect(exchange, branchUrl(franchiseId, branchId),
                                "admin.flash.deleted", product.esName())));
    }

    private Rendering.Builder<?> parents(Rendering.Builder<?> builder, String franchiseId, String branchId) {
        return builder
                .modelAttribute("franchise", franchises.findActiveById(franchiseId))
                .modelAttribute("branch", branches.findActiveById(franchiseId, branchId));
    }

    private static String branchUrl(String franchiseId, String branchId) {
        return "/admin/franchises/" + franchiseId + "/branches/" + branchId;
    }

    private static String editUrl(String franchiseId, String branchId, String productId) {
        return branchUrl(franchiseId, branchId) + "/products/" + productId + "/edit";
    }
}
