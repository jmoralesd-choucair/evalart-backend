package com.evalart.franchises.admin.view;

import java.util.List;
import java.util.stream.Collectors;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class MongoStatsService {

    private static final Logger log = LoggerFactory.getLogger(MongoStatsService.class);
    private static final String DELETED_AT = "deletedAt";
    private static final Query ACTIVE = new Query(Criteria.where(DELETED_AT).is(null));

    private final ReactiveMongoTemplate mongo;

    public MongoStatsService(ReactiveMongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Mono<List<CollectionStats>> collections() {
        return Flux.fromArray(DatabaseCollection.values()).concatMap(this::statsOf).collectList();
    }

    private Mono<CollectionStats> statsOf(DatabaseCollection collection) {
        String name = collection.collectionName();
        Mono<Long> total = mongo.count(new Query(), name);
        Mono<Long> active = collection.softDeletable() ? mongo.count(ACTIVE, name) : total;
        Mono<List<IndexRow>> indexes = mongo.indexOps(name).getIndexInfo().map(MongoStatsService::toRow).collectList();
        Mono<Document> sizes = collectionSizes(name).defaultIfEmpty(new Document());
        return Mono.zip(total, active, indexes, sizes).map(parts -> new CollectionStats(
                name,
                collection.softDeletable(),
                parts.getT1(),
                parts.getT2(),
                collection.softDeletable() ? parts.getT1() - parts.getT2() : 0,
                number(parts.getT4(), "size"),
                number(parts.getT4(), "storageSize"),
                parts.getT3()));
    }

    // collStats is unavailable on some managed deployments; the page must render without sizes then.
    private Mono<Document> collectionSizes(String collectionName) {
        return mongo.executeCommand(new Document("collStats", collectionName))
                .onErrorResume(error -> {
                    log.debug("collStats failed for {}: {}", collectionName, error.toString());
                    return Mono.empty();
                });
    }

    private static Long number(Document stats, String field) {
        return stats.get(field) instanceof Number value ? value.longValue() : null;
    }

    private static IndexRow toRow(IndexInfo info) {
        String keys = info.getIndexFields().stream().map(MongoStatsService::describe).collect(Collectors.joining(", "));
        return new IndexRow(info.getName(), keys, info.isUnique(), info.getExpireAfter().map(IndexRow.Ttl::of).orElse(null));
    }

    private static String describe(IndexField field) {
        if (field.isGeo()) {
            return field.getKey() + ": geo";
        }
        if (field.getDirection() == null) {
            return field.getKey() + ": text";
        }
        return field.getKey() + ": " + (field.getDirection() == Sort.Direction.ASC ? 1 : -1);
    }
}
