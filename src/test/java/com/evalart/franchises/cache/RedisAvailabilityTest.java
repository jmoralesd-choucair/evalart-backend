package com.evalart.franchises.cache;

import static org.assertj.core.api.Assertions.assertThat;

import com.evalart.franchises.config.CacheProperties;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RedisAvailabilityTest {

    static final Duration RETRY_AFTER = Duration.ofSeconds(30);

    MutableClock clock = new MutableClock(Instant.parse("2026-03-10T12:00:00Z"));
    RedisAvailability availability = new RedisAvailability(
            clock, new CacheProperties(true, Duration.ofMinutes(10), Duration.ofSeconds(1), RETRY_AFTER));

    @Test
    void startsAvailable() {
        assertThat(availability.isBypassed()).isFalse();
    }

    @Test
    void bypassesUntilTheRetryWindowElapses() {
        availability.recordFailure();

        assertThat(availability.isBypassed()).isTrue();
        clock.advance(RETRY_AFTER.minusMillis(1));
        assertThat(availability.isBypassed()).isTrue();
        clock.advance(Duration.ofMillis(1));
        assertThat(availability.isBypassed()).isFalse();
    }

    @Test
    void anotherFailureExtendsTheWindow() {
        availability.recordFailure();
        clock.advance(Duration.ofSeconds(20));
        availability.recordFailure();
        clock.advance(Duration.ofSeconds(20));

        assertThat(availability.isBypassed()).isTrue();
    }

    @Test
    void successClearsTheBypass() {
        availability.recordFailure();
        availability.recordSuccess();

        assertThat(availability.isBypassed()).isFalse();
    }
}
