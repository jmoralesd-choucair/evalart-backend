package com.evalart.franchises.cache;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class CacheStatisticsTest {

    @Test
    void sumsHitsAndMissesAcrossCachesAndComputesTheRatio() {
        var meters = new SimpleMeterRegistry();
        meters.counter("franchises.cache.requests", "cache", "detail", "result", "hit").increment(3);
        meters.counter("franchises.cache.requests", "cache", "top-stock", "result", "hit").increment();
        meters.counter("franchises.cache.requests", "cache", "detail", "result", "miss").increment();
        meters.counter("franchises.cache.evictions").increment(2);

        var statistics = CacheStatistics.read(meters);

        assertThat(statistics).isEqualTo(new CacheStatistics(4, 1, 2));
        assertThat(statistics.hitRatio()).isEqualTo(0.8);
    }

    @Test
    void emptyRegistryYieldsZeroRatioWithoutDividingByZero() {
        assertThat(CacheStatistics.read(new SimpleMeterRegistry()).hitRatio()).isZero();
    }
}
