package com.evalart.franchises.event;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.config.EventsProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.ReactiveSubscription.ChannelMessage;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.ReactiveRedisMessageListenerContainer;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

class ChangeEventStreamTest {

    private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");

    ReactiveRedisMessageListenerContainer container = mock(ReactiveRedisMessageListenerContainer.class);
    JsonMapper json = JsonMapper.builder().build();

    static EntityChangedEvent event(String id, String franchiseId, int stock) {
        return new EntityChangedEvent(id, NOW, AuditAction.UPDATE, "Product", "p-" + id, franchiseId, "b1",
                "Hamburguesa Clásica", null, stock);
    }

    private ChangeEventStream streamWith(boolean redisEnabled) {
        return new ChangeEventStream(() -> container, json,
                new EventsProperties(redisEnabled, Duration.ofSeconds(15), Duration.ofSeconds(1)));
    }

    @Test
    void localDeliveryReachesEverySubscriber() {
        ChangeEventStream stream = streamWith(false);
        StepVerifier first = StepVerifier.create(stream.events().take(2)).expectNext(event("1", "f1", 5), event("2", "f2", 6)).expectComplete()
                .verifyLater();
        StepVerifier second = StepVerifier.create(stream.events().take(1)).expectNext(event("1", "f1", 5)).expectComplete().verifyLater();

        stream.deliver(event("1", "f1", 5));
        stream.deliver(event("2", "f2", 6));

        first.verify(Duration.ofSeconds(2));
        second.verify(Duration.ofSeconds(2));
    }

    @Test
    void franchiseStreamOnlyEmitsThatFranchise() {
        ChangeEventStream stream = streamWith(false);
        StepVerifier verifier = StepVerifier.create(stream.eventsOfFranchise("f2").take(1))
                .expectNext(event("2", "f2", 6)).expectComplete().verifyLater();

        stream.deliver(event("1", "f1", 5));
        stream.deliver(event("2", "f2", 6));

        verifier.verify(Duration.ofSeconds(2));
    }

    @Test
    void eventsReceivedFromRedisAreFannedOutLocally() {
        Sinks.Many<ChannelMessage<String, String>> redisChannel = Sinks.many().unicast().onBackpressureBuffer();
        when(container.receive(any(ChannelTopic.class))).thenReturn(redisChannel.asFlux().map(message -> message));
        when(container.destroyLater()).thenReturn(Mono.empty());
        ChangeEventStream stream = streamWith(true);
        StepVerifier verifier = StepVerifier.create(stream.events().take(1))
                .expectNext(event("1", "f1", 5)).expectComplete().verifyLater();

        stream.start();
        redisChannel.tryEmitNext(new ChannelMessage<>(ChangeEventStream.CHANNEL, "not json"));
        redisChannel.tryEmitNext(new ChannelMessage<>(ChangeEventStream.CHANNEL, json.writeValueAsString(event("1", "f1", 5))));

        verifier.verify(Duration.ofSeconds(2));
        stream.stop();
    }

    @Test
    void redisSubscriptionIsNotOpenedWhenDisabled() {
        ChangeEventStream stream = streamWith(false);

        stream.start();

        verifyNoInteractions(container);
    }

    @Test
    void subscriptionRecoversWhenRedisIsUnavailableAtFirst() {
        Sinks.Many<ChannelMessage<String, String>> redisChannel = Sinks.many().replay().all();
        when(container.receive(any(ChannelTopic.class))).thenReturn(redisChannel.asFlux().map(message -> message));
        when(container.destroyLater()).thenReturn(Mono.empty());
        AtomicInteger attempts = new AtomicInteger();
        ChangeEventStream stream = new ChangeEventStream(() -> {
            if (attempts.getAndIncrement() == 0) {
                throw new IllegalStateException("Unable to connect to Redis");
            }
            return container;
        }, json, new EventsProperties(true, Duration.ofSeconds(15), Duration.ofSeconds(1)));
        StepVerifier verifier = StepVerifier.create(stream.events().take(1))
                .expectNext(event("1", "f1", 5)).expectComplete().verifyLater();

        stream.start();
        redisChannel.tryEmitNext(new ChannelMessage<>(ChangeEventStream.CHANNEL, json.writeValueAsString(event("1", "f1", 5))));

        verifier.verify(Duration.ofSeconds(5));
        stream.stop();
    }
}
