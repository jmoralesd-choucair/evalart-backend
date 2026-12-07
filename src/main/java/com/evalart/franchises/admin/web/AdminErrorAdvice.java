package com.evalart.franchises.admin.web;

import com.evalart.franchises.domain.exception.DomainException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import java.net.URI;
import org.springframework.context.MessageSource;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@ControllerAdvice(basePackageClasses = AdminErrorAdvice.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class AdminErrorAdvice {

    private static final String HOME = "/admin";

    private final FlashMessages flash;

    // Built from the MessageSource instead of injected: @WebFluxTest slices of the REST controllers load every
    // ControllerAdvice but no plain components, so a FlashMessages bean dependency would break them.
    AdminErrorAdvice(MessageSource messages) {
        this.flash = new FlashMessages(messages);
    }

    @ExceptionHandler(DomainException.class)
    Mono<Void> domainFailure(DomainException failure, ServerWebExchange exchange) {
        String target = failure instanceof ResourceNotFoundException ? HOME : previousPage(exchange);
        return flash.error(exchange, failure).then(redirect(exchange, target));
    }

    @ExceptionHandler(WebExchangeBindException.class)
    Mono<Void> invalidInput(ServerWebExchange exchange) {
        return flash.error(exchange, "admin.error.invalid-input").then(redirect(exchange, previousPage(exchange)));
    }

    // Only the path of the Referer is reused so the redirect can never leave the panel.
    private String previousPage(ServerWebExchange exchange) {
        String referer = exchange.getRequest().getHeaders().getFirst(HttpHeaders.REFERER);
        if (referer == null) {
            return HOME;
        }
        try {
            URI uri = URI.create(referer);
            String path = uri.getRawPath();
            if (path == null || !path.startsWith(HOME)) {
                return HOME;
            }
            return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
        } catch (IllegalArgumentException malformedReferer) {
            return HOME;
        }
    }

    private Mono<Void> redirect(ServerWebExchange exchange, String target) {
        exchange.getResponse().setStatusCode(HttpStatus.SEE_OTHER);
        exchange.getResponse().getHeaders().setLocation(URI.create(target));
        return exchange.getResponse().setComplete();
    }
}
