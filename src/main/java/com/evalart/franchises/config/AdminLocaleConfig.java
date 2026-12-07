package com.evalart.franchises.config;

import com.evalart.franchises.i18n.Language;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.http.HttpCookie;
import org.springframework.http.ResponseCookie;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.i18n.LocaleContextResolver;

@Configuration(proxyBeanMethods = false)
public class AdminLocaleConfig {

    private static final String LANGUAGE_PARAM = "lang";
    private static final String LANGUAGE_COOKIE = "admin_lang";

    @Bean
    LocaleContextResolver localeContextResolver() {
        return new AdminLocaleContextResolver();
    }

    @Bean
    WebFilter adminLanguageCookieFilter() {
        return (exchange, chain) -> {
            String requested = exchange.getRequest().getQueryParams().getFirst(LANGUAGE_PARAM);
            if (isAdmin(exchange) && requested != null) {
                exchange.getResponse().addCookie(ResponseCookie.from(LANGUAGE_COOKIE, Language.fromCode(requested).code())
                        .path("/admin").maxAge(Duration.ofDays(365)).sameSite("Lax").build());
            }
            return chain.filter(exchange);
        };
    }

    private static boolean isAdmin(ServerWebExchange exchange) {
        return exchange.getRequest().getPath().value().startsWith("/admin");
    }

    private static final class AdminLocaleContextResolver implements LocaleContextResolver {

        @Override
        public LocaleContext resolveLocaleContext(ServerWebExchange exchange) {
            Language language = isAdmin(exchange) ? requestedLanguage(exchange) : Language.FALLBACK;
            return new SimpleLocaleContext(language.locale());
        }

        @Override
        public void setLocaleContext(ServerWebExchange exchange, LocaleContext localeContext) {
            throw new UnsupportedOperationException("The panel language is switched with ?lang=");
        }

        private Language requestedLanguage(ServerWebExchange exchange) {
            String param = exchange.getRequest().getQueryParams().getFirst(LANGUAGE_PARAM);
            if (param != null) {
                return Language.fromCode(param);
            }
            List<HttpCookie> cookies = exchange.getRequest().getCookies().get(LANGUAGE_COOKIE);
            return cookies == null || cookies.isEmpty() ? Language.FALLBACK : Language.fromCode(cookies.get(0).getValue());
        }
    }
}
