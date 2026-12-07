package com.evalart.franchises.config;

import org.springframework.core.annotation.Order;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

// Thymeleaf's th:action only emits the hidden CSRF field when the resolved token sits in the "_csrf" attribute;
// the security chain keeps it as a lazy Mono under CsrfToken's class name.
@Component
@Order(0)
public class CsrfTokenExposureFilter implements WebFilter {

    private static final String VIEW_ATTRIBUTE = "_csrf";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        Mono<CsrfToken> token = exchange.getAttribute(CsrfToken.class.getName());
        if (token == null || !exchange.getRequest().getPath().value().startsWith(SecurityConfig.ADMIN_PATH)) {
            return chain.filter(exchange);
        }
        return token.doOnNext(resolved -> exchange.getAttributes().put(VIEW_ATTRIBUTE, resolved))
                .then(Mono.defer(() -> chain.filter(exchange)));
    }
}
