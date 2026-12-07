package com.evalart.franchises.integration;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;

final class SseSubscription {

    private static final ParameterizedTypeReference<ServerSentEvent<JsonNode>> TYPE = new ParameterizedTypeReference<>() {
    };

    private SseSubscription() {
    }

    static Flux<ServerSentEvent<JsonNode>> open(int port, String uri) {
        return WebClient.create("http://localhost:" + port).get().uri(uri)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .retrieve()
                .bodyToFlux(TYPE);
    }

    static boolean isHeartbeat(ServerSentEvent<JsonNode> event) {
        return event.data() == null && "heartbeat".equals(event.comment());
    }
}
