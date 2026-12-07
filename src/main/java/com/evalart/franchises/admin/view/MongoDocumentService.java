package com.evalart.franchises.admin.view;

import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class MongoDocumentService {

    public static final int LATEST_LIMIT = 20;

    private static final JsonWriterSettings PRETTY_JSON = JsonWriterSettings.builder().indent(true).outputMode(JsonMode.RELAXED).build();
    private static final String DELETED_AT = "deletedAt";
    private static final String ID = "_id";

    private final ReactiveMongoTemplate mongo;

    public MongoDocumentService(ReactiveMongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Mono<List<String>> latest(DatabaseCollection collection, DeletedFilter deleted, String id) {
        return mongo.find(query(collection, deleted, id), Document.class, collection.collectionName())
                .map(document -> document.toJson(PRETTY_JSON))
                .collectList();
    }

    private Query query(DatabaseCollection collection, DeletedFilter deleted, String id) {
        List<Criteria> criteria = new ArrayList<>();
        if (collection.softDeletable() && deleted == DeletedFilter.ACTIVE) {
            criteria.add(Criteria.where(DELETED_AT).is(null));
        }
        if (collection.softDeletable() && deleted == DeletedFilter.DELETED) {
            criteria.add(Criteria.where(DELETED_AT).ne(null));
        }
        if (id != null && !id.isBlank()) {
            criteria.add(Criteria.where(ID).in(idCandidates(id.trim())));
        }
        Query query = criteria.isEmpty() ? new Query() : new Query(new Criteria().andOperator(criteria));
        return query.with(Sort.by(Sort.Direction.DESC, ID)).limit(LATEST_LIMIT);
    }

    // Spring Data stores valid 24-hex String ids as ObjectId, anything else stays a string.
    private List<Object> idCandidates(String id) {
        return ObjectId.isValid(id) ? List.of(new ObjectId(id), id) : List.of(id);
    }
}
