package com.evalart.franchises.admin.view;

public record TrashRow(
        String entityType,
        String id,
        String name,
        String context,
        String deletedAt,
        long daysRemaining,
        String restoreUrl) {
}
