package com.evalart.franchises.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.evalart.franchises.config.CacheProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

class CacheHealthIndicatorTest {

    ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
    CacheHealthIndicator indicator =
            new CacheHealthIndicator(redis, new CacheProperties(true, Duration.ofMinutes(10), Duration.ofMillis(200), Duration.ofSeconds(30)));

    @Test
    @SuppressWarnings("unchecked")
    void reportsRedisUpWhenPingSucceeds() {
        when(redis.execute(any(org.springframework.data.redis.core.ReactiveRedisCallback.class)))
                .thenReturn(Flux.just("PONG"));

        StepVerifier.create(indicator.health()).assertNext(health -> {
            assertThat(health.getStatus()).isEqualTo(Status.UP);
            assertThat(health.getDetails()).containsEntry("redis", "UP").containsEntry("mode", "redis");
        }).verifyComplete();
    }

    @Test
    @SuppressWarnings("unchecked")
    void staysUpAndReportsFallbackWhenRedisIsUnreachable() {
        when(redis.execute(any(org.springframework.data.redis.core.ReactiveRedisCallback.class)))
                .thenReturn(Flux.error(new IllegalStateException("connection refused")));

        StepVerifier.create(indicator.health()).assertNext(health -> {
            assertThat(health.getStatus()).isEqualTo(Status.UP);
            assertThat(health.getDetails()).containsEntry("redis", "DOWN").containsEntry("mode", "fallback-mongodb");
        }).verifyComplete();
    }
}
