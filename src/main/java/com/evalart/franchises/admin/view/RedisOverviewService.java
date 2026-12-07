package com.evalart.franchises.admin.view;

import com.evalart.franchises.cache.CacheHealthIndicator;
import com.evalart.franchises.cache.CacheKeyInfo;
import com.evalart.franchises.cache.CacheKeyInspector;
import com.evalart.franchises.cache.CacheStatistics;
import com.evalart.franchises.config.CacheProperties;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

@Service
public class RedisOverviewService {

    private static final String REDIS_UP = "UP";
    private static final Logger log = LoggerFactory.getLogger(RedisOverviewService.class);

    private final CacheProperties properties;
    private final CacheHealthIndicator health;
    private final CacheKeyInspector inspector;
    private final MeterRegistry meters;
    private final JsonMapper json;

    public RedisOverviewService(CacheProperties properties, CacheHealthIndicator health, CacheKeyInspector inspector,
                                MeterRegistry meters, JsonMapper json) {
        this.properties = properties;
        this.health = health;
        this.inspector = inspector;
        this.meters = meters;
        this.json = json;
    }

    public Mono<RedisView> overview() {
        CacheStatistics statistics = CacheStatistics.read(meters);
        if (!properties.enabled()) {
            return Mono.just(new RedisView(RedisState.DISABLED, statistics, List.of()));
        }
        return health.health()
                .filter(report -> REDIS_UP.equals(report.getDetails().get("redis")))
                .flatMap(report -> listKeys())
                .map(keys -> new RedisView(RedisState.UP, statistics, keys))
                .switchIfEmpty(Mono.fromSupplier(() -> new RedisView(RedisState.UNAVAILABLE, statistics, List.of())))
                .onErrorResume(error -> {
                    log.warn("Redis overview unavailable: {}", error.toString());
                    return Mono.just(new RedisView(RedisState.UNAVAILABLE, statistics, List.of()));
                });
    }

    public Mono<CacheEntryView> entry(String key) {
        return inspector.entry(key).map(entry -> new CacheEntryView(entry.info(), prettyPrint(entry.value())));
    }

    private String prettyPrint(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return json.writerWithDefaultPrettyPrinter().writeValueAsString(json.readTree(raw));
        } catch (RuntimeException notJson) {
            return raw;
        }
    }

    private Mono<List<CacheKeyInfo>> listKeys() {
        return inspector.keys().collectSortedList(Comparator.comparing(CacheKeyInfo::key));
    }
}
