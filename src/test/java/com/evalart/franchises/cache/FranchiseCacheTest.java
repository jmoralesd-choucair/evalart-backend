package com.evalart.franchises.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.evalart.franchises.config.CacheProperties;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.service.BranchWithProducts;
import com.evalart.franchises.service.FranchiseWithBranches;
import com.evalart.franchises.service.TopStockProduct;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

class FranchiseCacheTest {

    private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(10);
    private static final Duration RETRY_AFTER = Duration.ofSeconds(30);

    ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ReactiveValueOperations<String, String> values = mock(ReactiveValueOperations.class);
    SimpleMeterRegistry meters = new SimpleMeterRegistry();
    JsonMapper json = JsonMapper.builder().build();
    MutableClock clock = new MutableClock(NOW);
    RedisAvailability availability = new RedisAvailability(
            clock, new CacheProperties(true, TTL, Duration.ofSeconds(1), RETRY_AFTER));
    FranchiseCache cache;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
        cache = cacheWith(true);
    }

    private FranchiseCache cacheWith(boolean enabled) {
        return new FranchiseCache(redis, json, new CacheProperties(enabled, TTL, Duration.ofSeconds(1), RETRY_AFTER), meters, availability);
    }

    private static FranchiseWithBranches detail() {
        Product product = new Product("p1", "f1", "b1", "Hamburguesa Clásica", "Classic Burger", 25, 2L, NOW, NOW, null);
        Branch branch = new Branch("b1", "f1", "Sucursal Centro", null, NOW, NOW, null);
        Franchise franchise = new Franchise("f1", "Hamburguesas El Corral", "El Corral Burgers", NOW, NOW, null);
        return new FranchiseWithBranches(franchise, List.of(new BranchWithProducts(branch, List.of(product))));
    }

    private double requests(String cacheName, String result) {
        return meters.counter("franchises.cache.requests", "cache", cacheName, "result", result).count();
    }

    @Test
    void missLoadsFromSourceStoresWithTtlAndCountsMiss() {
        when(values.get("franchises:detail:f1")).thenReturn(Mono.empty());
        when(values.set(anyString(), anyString(), eq(TTL))).thenReturn(Mono.just(true));

        StepVerifier.create(cache.detail("f1", Mono.just(detail()))).expectNext(detail()).verifyComplete();

        verify(values).set(eq("franchises:detail:f1"), anyString(), eq(TTL));
        assertThat(requests("detail", "miss")).isEqualTo(1);
        assertThat(requests("detail", "hit")).isZero();
    }

    @Test
    void hitReturnsCachedValueWithoutCallingLoader() {
        String stored = json.writeValueAsString(detail());
        when(values.get("franchises:detail:f1")).thenReturn(Mono.just(stored));
        AtomicInteger loads = new AtomicInteger();

        StepVerifier.create(cache.detail("f1", Mono.fromSupplier(() -> {
                    loads.incrementAndGet();
                    return detail();
                })))
                .expectNext(detail())
                .verifyComplete();

        assertThat(loads).hasValue(0);
        assertThat(requests("detail", "hit")).isEqualTo(1);
        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void topStockIsCachedUnderItsOwnKeyAndRoundTrips() {
        Branch branch = new Branch("b1", "f1", "Sucursal Centro", null, NOW, NOW, null);
        Product product = new Product("p1", "f1", "b1", "Hamburguesa Clásica", null, 25, 0L, NOW, NOW, null);
        List<TopStockProduct> top = List.of(new TopStockProduct(branch, product));
        when(values.get("franchises:top-stock:f1")).thenReturn(Mono.just(json.writeValueAsString(top)));

        StepVerifier.create(cache.topStock("f1", Mono.error(new IllegalStateException("must not load"))))
                .expectNext(top)
                .verifyComplete();

        assertThat(requests("top-stock", "hit")).isEqualTo(1);
    }

    @Test
    void redisReadFailureFallsBackToSourceAndStillServes() {
        when(values.get(anyString())).thenReturn(Mono.error(new IllegalStateException("connection refused")));
        when(values.set(anyString(), anyString(), any(Duration.class))).thenReturn(Mono.error(new IllegalStateException("down")));

        StepVerifier.create(cache.detail("f1", Mono.just(detail()))).expectNext(detail()).verifyComplete();

        assertThat(requests("detail", "miss")).isEqualTo(1);
    }

    @Test
    void corruptedEntryIsTreatedAsMiss() {
        when(values.get(anyString())).thenReturn(Mono.just("{not json"));
        when(values.set(anyString(), anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        StepVerifier.create(cache.detail("f1", Mono.just(detail()))).expectNext(detail()).verifyComplete();

        assertThat(requests("detail", "miss")).isEqualTo(1);
    }

    @Test
    void sourceErrorsAreNotCachedNorSwallowed() {
        when(values.get(anyString())).thenReturn(Mono.empty());

        StepVerifier.create(cache.detail("f1", Mono.error(new IllegalArgumentException("missing"))))
                .expectError(IllegalArgumentException.class)
                .verify();

        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void evictDeletesBothKeysAndCountsEviction() {
        when(redis.delete(anyString(), anyString())).thenReturn(Mono.just(2L));

        StepVerifier.create(cache.evict("f1")).verifyComplete();

        verify(redis).delete("franchises:detail:f1", "franchises:top-stock:f1");
        assertThat(meters.counter("franchises.cache.evictions").count()).isEqualTo(1);
    }

    @Test
    void evictFailureNeverFailsTheCaller() {
        when(redis.delete(anyString(), anyString())).thenReturn(Mono.error(new IllegalStateException("down")));

        StepVerifier.create(cache.evict("f1")).verifyComplete();

        assertThat(meters.counter("franchises.cache.evictions").count()).isZero();
    }

    @Test
    void disabledCacheBypassesRedisEntirely() {
        FranchiseCache disabled = cacheWith(false);

        StepVerifier.create(disabled.detail("f1", Mono.just(detail()))).expectNext(detail()).verifyComplete();
        StepVerifier.create(disabled.evict("f1")).verifyComplete();

        verifyNoInteractions(redis, values);
    }

    @Test
    void bypassesRedisAfterAFailureAndRetriesOnceTheWindowElapses() {
        when(values.get(anyString())).thenReturn(Mono.error(new IllegalStateException("connection refused")));

        StepVerifier.create(cache.detail("f1", Mono.just(detail()))).expectNext(detail()).verifyComplete();
        StepVerifier.create(cache.detail("f1", Mono.just(detail()))).expectNext(detail()).verifyComplete();
        StepVerifier.create(cache.evict("f1")).verifyComplete();

        verify(values, times(1)).get(anyString());
        verify(redis, never()).delete(anyString(), anyString());

        clock.advance(RETRY_AFTER);
        when(values.get(anyString())).thenReturn(Mono.just(json.writeValueAsString(detail())));

        StepVerifier.create(cache.detail("f1", Mono.error(new IllegalStateException("must not load"))))
                .expectNext(detail())
                .verifyComplete();
        assertThat(availability.isBypassed()).isFalse();
    }

    @Test
    void corruptedEntryDoesNotTripTheBypass() {
        when(values.get(anyString())).thenReturn(Mono.just("{not json"));
        when(values.set(anyString(), anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        StepVerifier.create(cache.detail("f1", Mono.just(detail()))).expectNext(detail()).verifyComplete();

        assertThat(availability.isBypassed()).isFalse();
    }
}
