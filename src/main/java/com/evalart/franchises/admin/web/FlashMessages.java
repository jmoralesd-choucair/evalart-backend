package com.evalart.franchises.admin.web;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebSession;
import reactor.core.publisher.Mono;

@Component
public class FlashMessages {

    private static final String SESSION_KEY = "admin.flashes";

    private final MessageSource messages;

    public FlashMessages(MessageSource messages) {
        this.messages = messages;
    }

    public Mono<Void> success(ServerWebExchange exchange, String code, Object... arguments) {
        return add(exchange, Flash.SUCCESS, messages.getMessage(code, arguments, exchange.getLocaleContext().getLocale()));
    }

    public Mono<Void> error(ServerWebExchange exchange, MessageSourceResolvable problem) {
        return add(exchange, Flash.ERROR, messages.getMessage(problem, exchange.getLocaleContext().getLocale()));
    }

    public Mono<Void> error(ServerWebExchange exchange, String code, Object... arguments) {
        return add(exchange, Flash.ERROR, messages.getMessage(code, arguments, exchange.getLocaleContext().getLocale()));
    }

    public Mono<Rendering> successThenRedirect(ServerWebExchange exchange, String url, String code, Object... arguments) {
        return success(exchange, code, arguments).thenReturn(Rendering.redirectTo(url).build());
    }

    @SuppressWarnings("unchecked")
    static List<Flash> drain(WebSession session) {
        List<Flash> pending = (List<Flash>) session.getAttributes().remove(SESSION_KEY);
        return pending == null ? List.of() : pending;
    }

    @SuppressWarnings("unchecked")
    private Mono<Void> add(ServerWebExchange exchange, String type, String text) {
        return exchange.getSession().doOnNext(session -> ((List<Flash>) session.getAttributes()
                .computeIfAbsent(SESSION_KEY, key -> new ArrayList<Flash>())).add(new Flash(type, text))).then();
    }
}
