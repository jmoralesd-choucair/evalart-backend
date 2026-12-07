package com.evalart.franchises.event;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.evalart.franchises.cache.RedisAvailability;
import com.evalart.franchises.config.CacheProperties;
import com.evalart.franchises.config.EventsProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

class RedisChangeEventPublisherTest {

    ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
    ChangeEventStream stream = mock(ChangeEventStream.class);
    JsonMapper json = JsonMapper.builder().build();
    EntityChangedEvent event = ChangeEventStreamTest.event("1", "f1", 5);

    RedisAvailability availability = new RedisAvailability(
            Clock.fixed(Instant.parse("2026-03-10T12:00:00Z"), ZoneOffset.UTC), new CacheProperties(true, Duration.ofMinutes(10), Duration.ofSeconds(1), Duration.ofSeconds(30)));

    private RedisChangeEventPublisher publisher(boolean redisEnabled) {
        return new RedisChangeEventPublisher(redis, stream, json,
                new EventsProperties(redisEnabled, Duration.ofSeconds(15), Duration.ofMillis(200)), availability);
    }

    @Test
    void publishesJsonOnTheEventsChannelAndLeavesFanOutToTheSubscription() {
        when(redis.convertAndSend(eq(ChangeEventStream.CHANNEL), anyString())).thenReturn(Mono.just(2L));

        StepVerifier.create(publisher(true).publish(event)).verifyComplete();

        verify(redis).convertAndSend(ChangeEventStream.CHANNEL, json.writeValueAsString(event));
        verify(stream, never()).deliver(event);
    }

    @Test
    void deliversLocallyWhenNobodyIsListeningOnRedis() {
        when(redis.convertAndSend(anyString(), anyString())).thenReturn(Mono.just(0L));

        StepVerifier.create(publisher(true).publish(event)).verifyComplete();

        verify(stream).deliver(event);
    }

    @Test
    void redisFailureNeverFailsTheCallerAndFallsBackToLocalDelivery() {
        when(redis.convertAndSend(anyString(), anyString())).thenReturn(Mono.error(new IllegalStateException("connection refused")));

        StepVerifier.create(publisher(true).publish(event)).verifyComplete();

        verify(stream).deliver(event);
    }

    @Test
    void slowRedisTimesOutAndFallsBackToLocalDelivery() {
        when(redis.convertAndSend(anyString(), anyString())).thenReturn(Mono.never());

        StepVerifier.create(publisher(true).publish(event)).verifyComplete();

        verify(stream).deliver(event);
    }

    @Test
    void disabledRedisDeliversStraightToTheLocalStream() {
        StepVerifier.create(publisher(false).publish(event)).verifyComplete();

        verify(stream).deliver(event);
        verifyNoInteractions(redis);
    }

    @Test
    void publishAllKeepsEventOrder() {
        when(redis.convertAndSend(anyString(), anyString())).thenReturn(Mono.just(0L));
        EntityChangedEvent second = ChangeEventStreamTest.event("2", "f1", 6);

        StepVerifier.create(publisher(true).publishAll(List.of(event, second))).verifyComplete();

        InOrder order = inOrder(stream);
        order.verify(stream).deliver(event);
        order.verify(stream).deliver(second);
    }

    @Test
    void skipsRedisAfterAFailureAndDeliversLocally() {
        when(redis.convertAndSend(anyString(), anyString())).thenReturn(Mono.error(new IllegalStateException("down")));
        RedisChangeEventPublisher publisher = publisher(true);

        StepVerifier.create(publisher.publish(event)).verifyComplete();
        StepVerifier.create(publisher.publish(event)).verifyComplete();

        verify(redis, times(1)).convertAndSend(anyString(), anyString());
        verify(stream, times(2)).deliver(event);
    }
}
