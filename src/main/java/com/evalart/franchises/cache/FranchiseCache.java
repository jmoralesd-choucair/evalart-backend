package com.evalart.franchises.cache;

import com.evalart.franchises.config.CacheProperties;
import com.evalart.franchises.service.FranchiseWithBranches;
import com.evalart.franchises.service.TopStockProduct;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
public class FranchiseCache {

    private static final Logger log = LoggerFactory.getLogger(FranchiseCache.class);

    public static final String KEY_PREFIX = "franchises:";
    public static final String KEY_PATTERN = KEY_PREFIX + "*";

    static final String REQUESTS_METER = "franchises.cache.requests";
    static final String EVICTIONS_METER = "franchises.cache.evictions";

    private static final String DETAIL_KEY_PREFIX = KEY_PREFIX + "detail:";
    private static final String TOP_STOCK_KEY_PREFIX = KEY_PREFIX + "top-stock:";
    private static final int SCAN_BATCH_SIZE = 200;
    private static final int FLUSH_TIMEOUT_FACTOR = 10;

    private static final TypeReference<FranchiseWithBranches> DETAIL_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<TopStockProduct>> TOP_STOCK_TYPE = new TypeReference<>() {
    };

    private final ReactiveStringRedisTemplate redis;
    private final JsonMapper json;
    private final CacheProperties properties;
    private final MeterRegistry meters;
    private final RedisAvailability availability;

    public FranchiseCache(
            ReactiveStringRedisTemplate redis,
            JsonMapper json,
            CacheProperties properties,
            MeterRegistry meters,
            RedisAvailability availability) {
        this.redis = redis;
        this.availability = availability;
        this.json = json;
        this.properties = properties;
        this.meters = meters;
    }

    public Mono<FranchiseWithBranches> detail(String franchiseId, Mono<FranchiseWithBranches> loader) {
        return cached("detail", DETAIL_KEY_PREFIX + franchiseId, DETAIL_TYPE, loader);
    }

    public Mono<List<TopStockProduct>> topStock(String franchiseId, Mono<List<TopStockProduct>> loader) {
        return cached("top-stock", TOP_STOCK_KEY_PREFIX + franchiseId, TOP_STOCK_TYPE, loader);
    }

    public Mono<Void> evict(String franchiseId) {
        if (!properties.enabled() || availability.isBypassed()) {
            return Mono.empty();
        }
        return redis.delete(DETAIL_KEY_PREFIX + franchiseId, TOP_STOCK_KEY_PREFIX + franchiseId)
                .timeout(properties.commandTimeout())
                .doOnSuccess(removed -> availability.recordSuccess())
                .doOnError(error -> availability.recordFailure())
                .doOnSuccess(removed -> meters.counter(EVICTIONS_METER).increment())
                .onErrorResume(error -> {
                    log.warn("Cache eviction failed for franchise {}; entries expire after {}: {}",
                            franchiseId, properties.ttl(), error.toString());
                    return Mono.empty();
                })
                .then();
    }

    public Mono<Long> flush() {
        if (!properties.enabled() || availability.isBypassed()) {
            return Mono.error(new IllegalStateException("The Redis cache is not available"));
        }
        // SCAN walks the whole keyspace in batches, so it gets more time than a single command.
        return redis.delete(redis.scan(ScanOptions.scanOptions().match(KEY_PATTERN).count(SCAN_BATCH_SIZE).build()))
                .timeout(properties.commandTimeout().multipliedBy(FLUSH_TIMEOUT_FACTOR))
                .doOnSuccess(removed -> availability.recordSuccess())
                .doOnError(error -> availability.recordFailure());
    }

    private <T> Mono<T> cached(String cacheName, String key, TypeReference<T> type, Mono<T> loader) {
        if (!properties.enabled()) {
            return loader;
        }
        if (availability.isBypassed()) {
            countRequest(cacheName, "miss");
            return loader;
        }
        return lookup(key, type)
                .doOnNext(value -> countRequest(cacheName, "hit"))
                .switchIfEmpty(Mono.defer(() -> {
                    countRequest(cacheName, "miss");
                    return loader.flatMap(value -> store(key, value).thenReturn(value));
                }));
    }

    private <T> Mono<T> lookup(String key, TypeReference<T> type) {
        return redis.opsForValue().get(key)
                .timeout(properties.commandTimeout())
                .doOnSuccess(raw -> availability.recordSuccess())
                .doOnError(error -> availability.recordFailure())
                .map(raw -> json.readValue(raw, type))
                .onErrorResume(error -> {
                    log.warn("Cache read failed for {}; falling back to MongoDB: {}", key, error.toString());
                    return Mono.empty();
                });
    }

    private Mono<Void> store(String key, Object value) {
        if (availability.isBypassed()) {
            return Mono.empty();
        }
        return Mono.fromSupplier(() -> json.writeValueAsString(value))
                .flatMap(raw -> redis.opsForValue().set(key, raw, properties.ttl())
                        .timeout(properties.commandTimeout())
                        .doOnSuccess(stored -> availability.recordSuccess())
                        .doOnError(error -> availability.recordFailure()))
                .onErrorResume(error -> {
                    log.warn("Cache write failed for {}: {}", key, error.toString());
                    return Mono.empty();
                })
                .then();
    }

    private void countRequest(String cacheName, String result) {
        meters.counter(REQUESTS_METER, "cache", cacheName, "result", result).increment();
    }
}
