package com.evalart.franchises.cache;

import java.time.Duration;

public record CacheKeyInfo(String key, String type, Duration ttl, Long sizeBytes) {
}
