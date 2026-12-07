package com.evalart.franchises.domain.repository;

import com.evalart.franchises.domain.model.Product;
import java.time.Instant;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
public class ProductStockStore {

    public static final int MAX_STOCK = 1_000_000;

    private final ReactiveMongoTemplate mongo;

    public ProductStockStore(ReactiveMongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Mono<Product> applyDelta(String franchiseId, String branchId, String productId, int delta, Instant now) {
        Criteria stockGuard = delta < 0 ? Criteria.where("stock").gte(-delta) : Criteria.where("stock").lte(MAX_STOCK - delta);
        Query query = activeProduct(franchiseId, branchId, productId).addCriteria(stockGuard);
        Update update = new Update().inc("stock", delta).inc("version", 1).set("updatedAt", now);
        return mongo.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), Product.class);
    }

    public Mono<Product> setStock(
            String franchiseId, String branchId, String productId, int stock, Long expectedVersion, Instant now) {
        Query query = activeProduct(franchiseId, branchId, productId);
        if (expectedVersion != null) {
            query.addCriteria(Criteria.where("version").is(expectedVersion));
        }
        Update update = new Update().set("stock", stock).inc("version", 1).set("updatedAt", now);
        return mongo.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), Product.class);
    }

    private Query activeProduct(String franchiseId, String branchId, String productId) {
        return new Query(Criteria.where("id").is(productId)
                .and("branchId").is(branchId)
                .and("franchiseId").is(franchiseId)
                .and("deletedAt").is(null));
    }
}
