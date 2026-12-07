package com.evalart.franchises.audit;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class ApiActorProvider implements ActorProvider {

    public static final String ACTOR = "api";

    @Override
    public Mono<String> currentActor() {
        return Mono.just(ACTOR);
    }
}
