package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.form.NamesForm;
import com.evalart.franchises.admin.view.DeleteImpactService;
import com.evalart.franchises.admin.view.FranchiseListService;
import com.evalart.franchises.admin.view.PageParams;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.service.FranchiseService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Controller
@RequestMapping("/admin/franchises")
class FranchiseAdminController {

    private static final String LIST_URL = "/admin/franchises";

    private final FranchiseService franchises;
    private final FranchiseListService listing;
    private final DeleteImpactService impact;
    private final FlashMessages flash;

    FranchiseAdminController(
            FranchiseService franchises, FranchiseListService listing, DeleteImpactService impact, FlashMessages flash) {
        this.franchises = franchises;
        this.listing = listing;
        this.impact = impact;
        this.flash = flash;
    }

    @GetMapping
    Rendering list(@RequestParam(required = false) String q, @RequestParam(required = false) Integer page,
                   @RequestParam(required = false) Integer size) {
        return Rendering.view("admin/franchises/list")
                .modelAttribute("q", q == null ? "" : q)
                .modelAttribute("result", listing.search(q, PageParams.of(page, size)))
                .build();
    }

    @GetMapping("/new")
    Rendering newForm() {
        return Rendering.view("admin/franchises/form").modelAttribute("form", NamesForm.empty()).build();
    }

    @PostMapping
    Mono<Rendering> create(@ModelAttribute NamesForm form, ServerWebExchange exchange) {
        return franchises.create(form.toNames())
                .flatMap(saved -> flash.successThenRedirect(exchange, LIST_URL + "/" + saved.id(),
                        "admin.flash.created", saved.esName()));
    }

    @GetMapping("/{id}")
    Rendering detail(@PathVariable String id) {
        return Rendering.view("admin/franchises/detail").modelAttribute("detail", franchises.findDetail(id)).build();
    }

    @GetMapping("/{id}/edit")
    Rendering editForm(@PathVariable String id) {
        Mono<Franchise> franchise = franchises.findActiveById(id);
        return Rendering.view("admin/franchises/form")
                .modelAttribute("franchise", franchise)
                .modelAttribute("form", franchise.map(NamesForm::of))
                .build();
    }

    @PostMapping("/{id}/edit")
    Mono<Rendering> edit(@PathVariable String id, @ModelAttribute NamesForm form, ServerWebExchange exchange) {
        return franchises.rename(id, form.toNames())
                .flatMap(saved -> flash.successThenRedirect(exchange, LIST_URL + "/" + id,
                        "admin.flash.updated", saved.esName()));
    }

    @GetMapping("/{id}/delete")
    Rendering confirmDelete(@PathVariable String id) {
        return Rendering.view("admin/franchises/delete")
                .modelAttribute("franchise", franchises.findActiveById(id))
                .modelAttribute("impact", impact.ofFranchise(id))
                .build();
    }

    @PostMapping("/{id}/delete")
    Mono<Rendering> delete(@PathVariable String id, ServerWebExchange exchange) {
        return franchises.findActiveById(id)
                .flatMap(franchise -> franchises.delete(id)
                        .then(flash.successThenRedirect(exchange, LIST_URL, "admin.flash.deleted", franchise.esName())));
    }
}
