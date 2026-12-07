package com.evalart.franchises.cache;

import com.evalart.franchises.config.CacheProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

@Component
public class RedisAvailability {

    private final Clock clock;
    private final CacheProperties properties;
    private final AtomicReference<Instant> retryAt = new AtomicReference<>();

    public RedisAvailability(Clock clock, CacheProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    public boolean isBypassed() {
        Instant until = retryAt.get();
        return until != null && clock.instant().isBefore(until);
    }

    public void recordFailure() {
        retryAt.set(clock.instant().plus(properties.retryAfter()));
    }

    public void recordSuccess() {
        retryAt.set(null);
    }
}
