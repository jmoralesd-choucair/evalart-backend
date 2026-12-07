package com.evalart.franchises.admin.web;

import com.evalart.franchises.config.AdminProperties;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.i18n.RequestLanguage;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebSession;
import org.springframework.web.util.UriComponentsBuilder;

@ControllerAdvice(basePackageClasses = PanelModelAdvice.class)
class PanelModelAdvice {

    private final AdminProperties admin;

    PanelModelAdvice(AdminProperties admin) {
        this.admin = admin;
    }

    @ModelAttribute("authEnabled")
    boolean authEnabled() {
        return admin.authEnabled();
    }

    @ModelAttribute("language")
    Language language(ServerWebExchange exchange) {
        return RequestLanguage.of(exchange);
    }

    @ModelAttribute("eventsUrl")
    String eventsUrl(ServerWebExchange exchange) {
        return RequestLanguage.of(exchange) == Language.EN ? "/api/v1/en/events" : "/api/v1/es/eventos";
    }

    @ModelAttribute("flashes")
    List<Flash> flashes(WebSession session) {
        return FlashMessages.drain(session);
    }

    @ModelAttribute("username")
    String username(Principal principal) {
        return principal == null ? null : principal.getName();
    }

    @ModelAttribute("languageUrls")
    LanguageUrls languageUrls(ServerWebExchange exchange) {
        return new LanguageUrls(urlWith(exchange, Language.ES), urlWith(exchange, Language.EN));
    }

    private String urlWith(ServerWebExchange exchange, Language language) {
        return UriComponentsBuilder.fromPath(exchange.getRequest().getPath().value())
                .queryParams(exchange.getRequest().getQueryParams())
                .replaceQueryParam("lang", language.code())
                .build().encode().toUriString();
    }

    public record LanguageUrls(String es, String en) {
    }
}
