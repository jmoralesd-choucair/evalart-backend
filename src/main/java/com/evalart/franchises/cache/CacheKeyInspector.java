package com.evalart.franchises.cache;

import com.evalart.franchises.config.CacheProperties;
import java.time.Duration;
import org.springframework.data.redis.connection.DataType;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class CacheKeyInspector {

    public static final int MAX_KEYS = 200;

    private static final int SCAN_BATCH_SIZE = 200;
    private static final int SCAN_TIMEOUT_FACTOR = 10;

    private final ReactiveStringRedisTemplate redis;
    private final CacheProperties properties;

    public CacheKeyInspector(ReactiveStringRedisTemplate redis, CacheProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public Flux<CacheKeyInfo> keys() {
        // SCAN instead of KEYS: KEYS blocks Redis while it walks the whole keyspace.
        return redis.scan(ScanOptions.scanOptions().match(FranchiseCache.KEY_PATTERN).count(SCAN_BATCH_SIZE).build())
                .take(MAX_KEYS)
                .concatMap(this::describe)
                .timeout(properties.commandTimeout().multipliedBy(SCAN_TIMEOUT_FACTOR));
    }

    public Mono<CacheEntry> entry(String key) {
        if (!key.startsWith(FranchiseCache.KEY_PREFIX)) {
            return Mono.empty();
        }
        return describe(key)
                .flatMap(info -> redis.opsForValue().get(key)
                        .map(value -> new CacheEntry(info, value))
                        .defaultIfEmpty(new CacheEntry(info, null)))
                .timeout(properties.commandTimeout());
    }

    private Mono<CacheKeyInfo> describe(String key) {
        Mono<String> type = redis.type(key).map(DataType::code);
        Mono<Duration> ttl = redis.getExpire(key).defaultIfEmpty(Duration.ZERO);
        Mono<Long> size = redis.opsForValue().size(key).onErrorResume(error -> Mono.empty()).defaultIfEmpty(-1L);
        return Mono.zip(type, ttl, size)
                .filter(parts -> !"none".equals(parts.getT1()))
                .map(parts -> new CacheKeyInfo(
                        key,
                        parts.getT1(),
                        parts.getT2().isNegative() || parts.getT2().isZero() ? null : parts.getT2(),
                        parts.getT3() < 0 ? null : parts.getT3()));
    }
}
