package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.form.NamesForm;
import com.evalart.franchises.admin.view.DeleteImpactService;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.service.BranchService;
import com.evalart.franchises.service.FranchiseService;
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
@RequestMapping("/admin/franchises/{franchiseId}/branches")
class BranchAdminController {

    private final FranchiseService franchises;
    private final BranchService branches;
    private final DeleteImpactService impact;
    private final FlashMessages flash;

    BranchAdminController(FranchiseService franchises, BranchService branches, DeleteImpactService impact, FlashMessages flash) {
        this.franchises = franchises;
        this.branches = branches;
        this.impact = impact;
        this.flash = flash;
    }

    @GetMapping("/new")
    Rendering newForm(@PathVariable String franchiseId) {
        return Rendering.view("admin/branches/form")
                .modelAttribute("franchise", franchises.findActiveById(franchiseId))
                .modelAttribute("form", NamesForm.empty())
                .build();
    }

    @PostMapping
    Mono<Rendering> create(@PathVariable String franchiseId, @ModelAttribute NamesForm form, ServerWebExchange exchange) {
        return branches.create(franchiseId, form.toNames())
                .flatMap(saved -> flash.successThenRedirect(exchange, branchUrl(franchiseId, saved.id()),
                        "admin.flash.created", saved.esName()));
    }

    @GetMapping("/{branchId}")
    Rendering detail(@PathVariable String franchiseId, @PathVariable String branchId) {
        return Rendering.view("admin/branches/detail")
                .modelAttribute("franchise", franchises.findActiveById(franchiseId))
                .modelAttribute("detail", branches.findDetail(franchiseId, branchId))
                .build();
    }

    @GetMapping("/{branchId}/edit")
    Rendering editForm(@PathVariable String franchiseId, @PathVariable String branchId) {
        Mono<Branch> branch = branches.findActiveById(franchiseId, branchId);
        return Rendering.view("admin/branches/form")
                .modelAttribute("franchise", franchises.findActiveById(franchiseId))
                .modelAttribute("branch", branch)
                .modelAttribute("form", branch.map(NamesForm::of))
                .build();
    }

    @PostMapping("/{branchId}/edit")
    Mono<Rendering> edit(@PathVariable String franchiseId, @PathVariable String branchId, @ModelAttribute NamesForm form,
                         ServerWebExchange exchange) {
        return branches.rename(franchiseId, branchId, form.toNames())
                .flatMap(saved -> flash.successThenRedirect(exchange, branchUrl(franchiseId, branchId),
                        "admin.flash.updated", saved.esName()));
    }

    @GetMapping("/{branchId}/delete")
    Rendering confirmDelete(@PathVariable String franchiseId, @PathVariable String branchId) {
        return Rendering.view("admin/branches/delete")
                .modelAttribute("franchise", franchises.findActiveById(franchiseId))
                .modelAttribute("branch", branches.findActiveById(franchiseId, branchId))
                .modelAttribute("impact", impact.ofBranch(branchId))
                .build();
    }

    @PostMapping("/{branchId}/delete")
    Mono<Rendering> delete(@PathVariable String franchiseId, @PathVariable String branchId, ServerWebExchange exchange) {
        return branches.findActiveById(franchiseId, branchId)
                .flatMap(branch -> branches.delete(franchiseId, branchId)
                        .then(flash.successThenRedirect(exchange, "/admin/franchises/" + franchiseId,
                                "admin.flash.deleted", branch.esName())));
    }

    private static String branchUrl(String franchiseId, String branchId) {
        return "/admin/franchises/" + franchiseId + "/branches/" + branchId;
    }
}
