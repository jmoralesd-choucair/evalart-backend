package com.evalart.franchises.event;

import java.util.List;
import reactor.core.publisher.Mono;

public interface ChangeEventPublisher {

    Mono<Void> publish(EntityChangedEvent event);

    Mono<Void> publishAll(List<EntityChangedEvent> events);
}
