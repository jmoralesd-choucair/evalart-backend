package com.evalart.franchises.audit;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

// The services have no access to the exchange, so the channel travels in the Reactor Context.
@Component
@Order(0)
public class ActorChannelFilter implements WebFilter {

    private static final String PANEL_PATH = "/admin";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ActorChannel channel = isPanel(exchange) ? ActorChannel.PANEL : ActorChannel.API;
        return chain.filter(exchange).contextWrite(context -> context.put(ActorChannel.CONTEXT_KEY, channel));
    }

    private static boolean isPanel(ServerWebExchange exchange) {
        String path = exchange.getRequest().getPath().value();
        return path.equals(PANEL_PATH) || path.startsWith(PANEL_PATH + "/");
    }
}
