package com.evalart.franchises.config;

import com.evalart.franchises.audit.AuditLog;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Configuration(proxyBeanMethods = false)
public class MongoConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoConfig.class);
    private static final String TTL_INDEX_NAME = "deletedAt_ttl";
    private static final String DELETED_AT = "deletedAt";

    private final ReactiveMongoTemplate mongoTemplate;
    private final SoftDeleteProperties softDeleteProperties;

    public MongoConfig(ReactiveMongoTemplate mongoTemplate, SoftDeleteProperties softDeleteProperties) {
        this.mongoTemplate = mongoTemplate;
        this.softDeleteProperties = softDeleteProperties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void createIndexesOnStartup() {
        ensureIndexes().subscribe(
                unused -> { },
                error -> log.error("Could not create MongoDB indexes", error));
    }

    public Mono<Void> ensureIndexes() {
        return Flux.concat(
                        ttlIndex(Franchise.class),
                        ttlIndex(Branch.class),
                        ttlIndex(Product.class),
                        index(Branch.class, new Index().on("franchiseId", Sort.Direction.ASC).named("branches_franchiseId")),
                        index(Product.class, new Index().on("branchId", Sort.Direction.ASC).named("products_branchId")),
                        index(Product.class, new Index().on("franchiseId", Sort.Direction.ASC).named("products_franchiseId")),
                        index(AuditLog.class, new Index().on("timestamp", Sort.Direction.DESC).named("audit_timestamp_desc")),
                        index(AuditLog.class, new Index()
                                .on("entityType", Sort.Direction.ASC)
                                .on("entityId", Sort.Direction.ASC)
                                .named("audit_entity")))
                .then();
    }

    private Mono<String> ttlIndex(Class<?> entity) {
        Index ttl = new Index()
                .on(DELETED_AT, Sort.Direction.ASC)
                .expire(softDeleteProperties.retention())
                .named(TTL_INDEX_NAME);
        return dropTtlIndexIfRetentionChanged(entity).then(index(entity, ttl));
    }

    // Mongo rejects createIndex with the same name and a different expireAfterSeconds
    private Mono<Void> dropTtlIndexIfRetentionChanged(Class<?> entity) {
        long expectedSeconds = softDeleteProperties.retention().toSeconds();
        return mongoTemplate.indexOps(entity).getIndexInfo()
                .filter(info -> TTL_INDEX_NAME.equals(info.getName()))
                .filter(info -> info.getExpireAfter().map(Duration::toSeconds).orElse(-1L) != expectedSeconds)
                .flatMap(info -> mongoTemplate.indexOps(entity).dropIndex(TTL_INDEX_NAME))
                .then();
    }

    private Mono<String> index(Class<?> entity, Index index) {
        return mongoTemplate.indexOps(entity).createIndex(index);
    }
}
