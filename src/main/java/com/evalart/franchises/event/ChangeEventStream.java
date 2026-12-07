package com.evalart.franchises.event;

import com.evalart.franchises.config.EventsProperties;
import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.ReactiveSubscription.Message;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.ReactiveRedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.util.retry.Retry;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ChangeEventStream implements SmartLifecycle {

    public static final String CHANNEL = "franchises:events";

    private static final Logger log = LoggerFactory.getLogger(ChangeEventStream.class);
    private static final Duration FIRST_RETRY_DELAY = Duration.ofSeconds(1);
    private static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);

    private final Sinks.Many<EntityChangedEvent> sink = Sinks.many().multicast().directBestEffort();
    private final Supplier<ReactiveRedisMessageListenerContainer> listenerContainerFactory;
    private final JsonMapper json;
    private final EventsProperties properties;
    private Disposable redisSubscription;

    @Autowired
    public ChangeEventStream(ReactiveRedisConnectionFactory connectionFactory, JsonMapper json, EventsProperties properties) {
        this(() -> new ReactiveRedisMessageListenerContainer(connectionFactory), json, properties);
    }

    // The container connects as soon as it is built, so it is created per subscription attempt to keep Redis optional at startup.
    ChangeEventStream(
            Supplier<ReactiveRedisMessageListenerContainer> listenerContainerFactory,
            JsonMapper json,
            EventsProperties properties) {
        this.listenerContainerFactory = listenerContainerFactory;
        this.json = json;
        this.properties = properties;
    }

    public Flux<EntityChangedEvent> events() {
        return sink.asFlux();
    }

    public Flux<EntityChangedEvent> eventsOfFranchise(String franchiseId) {
        return events().filter(event -> franchiseId.equals(event.franchiseId()));
    }

    // Also the single-instance fallback used by the publisher when Redis is unavailable.
    public synchronized void deliver(EntityChangedEvent event) {
        sink.tryEmitNext(event);
    }

    // Last to start and first to stop: the Redis connection factory is itself a lifecycle bean and rejects use while stopped.
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean isRunning() {
        return redisSubscription != null && !redisSubscription.isDisposed();
    }

    @Override
    public void start() {
        if (!properties.redisEnabled() || isRunning()) {
            return;
        }
        redisSubscription = Flux.usingWhen(
                        Mono.fromSupplier(listenerContainerFactory),
                        container -> container.receive(ChannelTopic.of(CHANNEL)),
                        ReactiveRedisMessageListenerContainer::destroyLater)
                .map(Message::getMessage)
                .flatMap(this::decode)
                .doOnNext(this::deliver)
                .retryWhen(Retry.backoff(Long.MAX_VALUE, FIRST_RETRY_DELAY)
                        .maxBackoff(MAX_RETRY_DELAY)
                        .doBeforeRetry(signal -> log.warn("Redis event subscription lost, retrying: {}", signal.failure().toString())))
                .subscribe();
    }

    @Override
    public void stop() {
        if (redisSubscription != null) {
            redisSubscription.dispose();
        }
    }

    private Mono<EntityChangedEvent> decode(String payload) {
        return Mono.fromSupplier(() -> json.readValue(payload, EntityChangedEvent.class))
                .onErrorResume(error -> {
                    log.warn("Discarding unreadable event payload", error);
                    return Mono.empty();
                });
    }
}
