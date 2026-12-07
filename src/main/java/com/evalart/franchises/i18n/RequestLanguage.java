package com.evalart.franchises.i18n;

import org.springframework.web.server.ServerWebExchange;

public final class RequestLanguage {

    private static final String ENGLISH_PREFIX = "/api/v1/en/";

    private static final String ADMIN_PREFIX = "/admin";

    private RequestLanguage() {
    }

    public static Language of(ServerWebExchange exchange) {
        String path = exchange.getRequest().getPath().value();
        if (path.startsWith(ADMIN_PREFIX)) {
            return Language.fromCode(exchange.getLocaleContext().getLocale().getLanguage());
        }
        return path.startsWith(ENGLISH_PREFIX) ? Language.EN : Language.ES;
    }
}
