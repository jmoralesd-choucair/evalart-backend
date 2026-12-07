package com.evalart.franchises.event;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.i18n.Translatable;
import java.time.Instant;
import java.util.UUID;

public record EntityChangedEvent(
        String eventId,
        Instant occurredAt,
        AuditAction action,
        String entityType,
        String entityId,
        String franchiseId,
        String branchId,
        String esName,
        String enName,
        Integer stock) implements Translatable {

    public static EntityChangedEvent of(AuditAction action, Franchise franchise, Instant occurredAt) {
        return new EntityChangedEvent(newId(), occurredAt, action, Franchise.class.getSimpleName(),
                franchise.id(), franchise.id(), null, franchise.esName(), franchise.enName(), null);
    }

    public static EntityChangedEvent of(AuditAction action, Branch branch, Instant occurredAt) {
        return new EntityChangedEvent(newId(), occurredAt, action, Branch.class.getSimpleName(),
                branch.id(), branch.franchiseId(), branch.id(), branch.esName(), branch.enName(), null);
    }

    public static EntityChangedEvent of(AuditAction action, Product product, Instant occurredAt) {
        return new EntityChangedEvent(newId(), occurredAt, action, Product.class.getSimpleName(),
                product.id(), product.franchiseId(), product.branchId(), product.esName(), product.enName(), product.stock());
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }
}
