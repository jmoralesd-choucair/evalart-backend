package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.view.CacheFlushService;
import com.evalart.franchises.admin.view.DatabaseCollection;
import com.evalart.franchises.admin.view.DeletedFilter;
import com.evalart.franchises.admin.view.MongoDocumentService;
import com.evalart.franchises.admin.view.MongoStatsService;
import com.evalart.franchises.admin.view.RedisOverviewService;
import com.evalart.franchises.config.AdminProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Controller
@RequestMapping("/admin/database")
class DatabaseAdminController {

    private static final String DATABASE_URL = "/admin/database";

    private final MongoStatsService mongoStats;
    private final MongoDocumentService documents;
    private final RedisOverviewService redis;
    private final CacheFlushService cacheFlush;
    private final AdminProperties admin;
    private final FlashMessages flash;

    DatabaseAdminController(MongoStatsService mongoStats, MongoDocumentService documents, RedisOverviewService redis,
                            CacheFlushService cacheFlush, AdminProperties admin, FlashMessages flash) {
        this.mongoStats = mongoStats;
        this.documents = documents;
        this.redis = redis;
        this.cacheFlush = cacheFlush;
        this.admin = admin;
        this.flash = flash;
    }

    @GetMapping
    Rendering overview() {
        return Rendering.view("admin/database/overview")
                .modelAttribute("collections", mongoStats.collections())
                .modelAttribute("redis", redis.overview())
                .modelAttribute("tools", admin.tools())
                .build();
    }

    @GetMapping("/mongo/{collection}")
    Rendering documents(
            @PathVariable String collection,
            @RequestParam(required = false) String filter,
            @RequestParam(required = false) String id) {
        DatabaseCollection target = DatabaseCollection.fromName(collection)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        DeletedFilter deleted = DeletedFilter.fromParam(filter);
        return Rendering.view("admin/database/documents")
                .modelAttribute("collection", target)
                .modelAttribute("filter", deleted)
                .modelAttribute("lookupId", id == null ? "" : id)
                .modelAttribute("documents", documents.latest(target, deleted, id))
                .modelAttribute("limit", MongoDocumentService.LATEST_LIMIT)
                .build();
    }

    @GetMapping("/redis/key")
    Rendering cacheKey(@RequestParam String name) {
        return Rendering.view("admin/database/cache-key")
                .modelAttribute("entry", redis.entry(name).switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))))
                .build();
    }

    @PostMapping("/redis/flush")
    Mono<Rendering> flushCache(ServerWebExchange exchange) {
        return cacheFlush.flush()
                .flatMap(removed -> flash.successThenRedirect(exchange, DATABASE_URL, "admin.flash.cache-flushed", removed))
                .onErrorResume(error -> flash.error(exchange, "admin.flash.cache-unavailable")
                        .thenReturn(Rendering.redirectTo(DATABASE_URL).build()));
    }
}
