package com.evalart.franchises.admin.view;

import java.util.List;

public record AuditRow(
        String timestamp,
        String actor,
        String action,
        String actionStyle,
        String entityType,
        String entityId,
        String entityName,
        List<ChangeLine> changes) {

    public record ChangeLine(String field, String from, String to, boolean transition) {
    }
}
