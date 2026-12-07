package com.evalart.franchises.cache;

import com.evalart.franchises.config.CacheProperties;
import java.util.Map;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.ReactiveHealthIndicator;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component("cache")
public class CacheHealthIndicator implements ReactiveHealthIndicator {

    private static final String MODE_REDIS = "redis";
    private static final String MODE_FALLBACK = "fallback-mongodb";

    private final ReactiveStringRedisTemplate redis;
    private final CacheProperties properties;

    public CacheHealthIndicator(ReactiveStringRedisTemplate redis, CacheProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public Mono<Health> health() {
        return redis.execute(connection -> connection.ping())
                .next()
                .timeout(properties.commandTimeout())
                .map(pong -> report("UP", MODE_REDIS, null))
                .onErrorResume(error -> Mono.just(report("DOWN", MODE_FALLBACK, error.getClass().getSimpleName())));
    }

    private Health report(String redisState, String mode, String error) {
        Health.Builder builder = Health.up().withDetails(Map.of("redis", redisState, "mode", mode));
        if (error != null) {
            builder.withDetail("error", error);
        }
        return builder.build();
    }
}
