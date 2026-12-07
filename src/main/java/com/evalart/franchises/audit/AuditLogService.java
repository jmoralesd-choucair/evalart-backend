package com.evalart.franchises.audit;

import java.time.Clock;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class AuditLogService {

    private final AuditLogRepository repository;
    private final ActorProvider actorProvider;
    private final Clock clock;

    public AuditLogService(AuditLogRepository repository, ActorProvider actorProvider, Clock clock) {
        this.repository = repository;
        this.actorProvider = actorProvider;
        this.clock = clock;
    }

    public Mono<AuditLog> record(
            AuditAction action,
            String entityType,
            String entityId,
            String entityName,
            Map<String, Object> changes) {
        return actorProvider.currentActor()
                .map(actor -> new AuditLog(null, clock.instant(), actor, action, entityType, entityId, entityName, changes))
                .flatMap(repository::save);
    }
}
