package com.evalart.franchises.admin.view;

import com.evalart.franchises.audit.AuditAction;

public record AuditFilter(String entityType, String action, String actor, String entityId) {

    public AuditFilter {
        entityType = blankToNull(entityType);
        action = blankToNull(action);
        actor = blankToNull(actor);
        entityId = blankToNull(entityId);
    }

    public AuditAction auditAction() {
        if (action == null) {
            return null;
        }
        try {
            return AuditAction.valueOf(action);
        } catch (IllegalArgumentException unknownAction) {
            return null;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
