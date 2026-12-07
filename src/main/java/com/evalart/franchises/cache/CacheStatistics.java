package com.evalart.franchises.cache;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

public record CacheStatistics(long hits, long misses, long evictions) {

    private static final String RESULT_TAG = "result";

    public static CacheStatistics read(MeterRegistry meters) {
        return new CacheStatistics(
                requests(meters, "hit"),
                requests(meters, "miss"),
                total(meters, FranchiseCache.EVICTIONS_METER));
    }

    public double hitRatio() {
        long requests = hits + misses;
        return requests == 0 ? 0 : (double) hits / requests;
    }

    private static long requests(MeterRegistry meters, String result) {
        return Math.round(meters.find(FranchiseCache.REQUESTS_METER).tag(RESULT_TAG, result)
                .counters().stream().mapToDouble(Counter::count).sum());
    }

    private static long total(MeterRegistry meters, String name) {
        return Math.round(meters.find(name).counters().stream().mapToDouble(Counter::count).sum());
    }
}
