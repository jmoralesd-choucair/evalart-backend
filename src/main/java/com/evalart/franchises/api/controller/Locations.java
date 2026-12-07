package com.evalart.franchises.api.controller;

import java.net.URI;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.util.UriComponentsBuilder;

final class Locations {

    private Locations() {
    }

    static URI ofCreated(ServerHttpRequest request, String id) {
        return UriComponentsBuilder.fromUri(request.getURI()).replaceQuery(null).path("/{id}").build(id);
    }
}
