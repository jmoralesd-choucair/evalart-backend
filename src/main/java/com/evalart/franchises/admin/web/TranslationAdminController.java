package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.view.PageParams;
import com.evalart.franchises.admin.view.TranslationEditor;
import com.evalart.franchises.admin.view.TranslationPageService;
import com.evalart.franchises.admin.view.TranslationType;
import com.evalart.franchises.i18n.Language;
import org.springframework.stereotype.Controller;
import com.evalart.franchises.admin.form.TranslationForm;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

@Controller
@RequestMapping("/admin/translations")
class TranslationAdminController {

    private static final String ALL = "all";

    private final TranslationPageService pages;
    private final TranslationEditor editor;
    private final FlashMessages flash;

    TranslationAdminController(TranslationPageService pages, TranslationEditor editor, FlashMessages flash) {
        this.pages = pages;
        this.editor = editor;
        this.flash = flash;
    }

    @GetMapping
    Rendering list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String filter,
            @RequestParam(required = false) Integer page,
            Language language) {
        return Rendering.view("admin/translations")
                .modelAttribute("translations", pages.build(
                        TranslationType.fromSlug(type), !ALL.equals(filter), PageParams.of(page, null), language))
                .build();
    }

    @PostMapping("/{type}/{id}")
    Mono<Rendering> save(
            @PathVariable String type,
            @PathVariable String id,
            @ModelAttribute TranslationForm form,
            @RequestParam(required = false) String filter,
            @RequestParam(required = false) Integer page,
            ServerWebExchange exchange) {
        TranslationType translationType = TranslationType.fromSlug(type);
        String back = UriComponentsBuilder.fromPath("/admin/translations")
                .queryParam("type", translationType.slug())
                .queryParam("filter", ALL.equals(filter) ? ALL : "missing")
                .queryParam("page", page == null ? 0 : page)
                .build().toUriString();
        return editor.setEnglishName(translationType, id, form.franchiseId(), form.branchId(), form.enName())
                .flatMap(esName -> flash.successThenRedirect(exchange, back, "admin.flash.translated", esName));
    }
}
