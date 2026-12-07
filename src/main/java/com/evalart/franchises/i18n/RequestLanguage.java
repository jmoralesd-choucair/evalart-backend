package com.evalart.franchises.i18n;

import org.springframework.web.server.ServerWebExchange;

public final class RequestLanguage {

    private static final String ENGLISH_PREFIX = "/api/v1/en/";

    private RequestLanguage() {
    }

    public static Language of(ServerWebExchange exchange) {
        return exchange.getRequest().getPath().value().startsWith(ENGLISH_PREFIX) ? Language.EN : Language.ES;
    }
}
