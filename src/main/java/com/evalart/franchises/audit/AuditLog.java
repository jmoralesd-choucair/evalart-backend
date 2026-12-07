package com.evalart.franchises.audit;

import java.time.Instant;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "audit_logs")
public record AuditLog(
        @Id String id,
        Instant timestamp,
        String actor,
        AuditAction action,
        String entityType,
        String entityId,
        String entityName,
        Map<String, Object> changes) {
}
