package com.evalart.franchises.audit;

import reactor.core.publisher.Mono;

public interface ActorProvider {

    Mono<String> currentActor();
}
