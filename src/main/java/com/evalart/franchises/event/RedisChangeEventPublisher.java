package com.evalart.franchises.event;

import com.evalart.franchises.cache.RedisAvailability;
import com.evalart.franchises.config.EventsProperties;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

@Component
public class RedisChangeEventPublisher implements ChangeEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RedisChangeEventPublisher.class);

    private final ReactiveStringRedisTemplate redis;
    private final ChangeEventStream stream;
    private final JsonMapper json;
    private final EventsProperties properties;
    private final RedisAvailability availability;

    public RedisChangeEventPublisher(
            ReactiveStringRedisTemplate redis,
            ChangeEventStream stream,
            JsonMapper json,
            EventsProperties properties,
            RedisAvailability availability) {
        this.availability = availability;
        this.redis = redis;
        this.stream = stream;
        this.json = json;
        this.properties = properties;
    }

    @Override
    public Mono<Void> publish(EntityChangedEvent event) {
        if (!properties.redisEnabled() || availability.isBypassed()) {
            stream.deliver(event);
            return Mono.empty();
        }
        return Mono.fromSupplier(() -> json.writeValueAsString(event))
                .flatMap(payload -> redis.convertAndSend(ChangeEventStream.CHANNEL, payload))
                .timeout(properties.publishTimeout())
                .doOnNext(receivers -> availability.recordSuccess())
                .doOnError(error -> availability.recordFailure())
                .filter(receivers -> receivers > 0)
                .switchIfEmpty(Mono.fromRunnable(() -> stream.deliver(event)))
                .onErrorResume(error -> {
                    log.warn("Redis publish failed for event {}; delivering to local subscribers only: {}", event.eventId(), error.toString());
                    stream.deliver(event);
                    return Mono.empty();
                })
                .then();
    }

    @Override
    public Mono<Void> publishAll(List<EntityChangedEvent> events) {
        return Flux.fromIterable(events).concatMap(this::publish).then();
    }
}
