package com.evalart.franchises.admin.view;

import com.evalart.franchises.audit.AuditLog;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class AuditQueryService {

    private final ReactiveMongoTemplate mongo;
    private final AuditRowMapper mapper;

    public AuditQueryService(ReactiveMongoTemplate mongo, AuditRowMapper mapper) {
        this.mongo = mongo;
        this.mapper = mapper;
    }

    public Mono<PageView<AuditRow>> search(AuditFilter filter, PageParams params) {
        Mono<Long> total = mongo.count(matching(filter), AuditLog.class);
        Mono<List<AuditRow>> rows = mongo.find(
                        matching(filter).with(Sort.by(Sort.Direction.DESC, "timestamp"))
                                .skip(params.offset()).limit(params.size()),
                        AuditLog.class)
                .map(mapper::toRow)
                .collectList();
        return Mono.zip(rows, total).map(tuple -> new PageView<>(tuple.getT1(), params.page(), params.size(), tuple.getT2()));
    }

    private Query matching(AuditFilter filter) {
        List<Criteria> criteria = new ArrayList<>();
        if (filter.entityType() != null) {
            criteria.add(Criteria.where("entityType").is(filter.entityType()));
        }
        if (filter.auditAction() != null) {
            criteria.add(Criteria.where("action").is(filter.auditAction()));
        }
        if (filter.actor() != null) {
            criteria.add(Criteria.where("actor").regex(
                    Pattern.compile("^" + Pattern.quote(filter.actor()) + "$", Pattern.CASE_INSENSITIVE)));
        }
        if (filter.entityId() != null) {
            criteria.add(Criteria.where("entityId").is(filter.entityId()));
        }
        return criteria.isEmpty() ? new Query() : new Query(new Criteria().andOperator(criteria));
    }
}
