package com.evalart.franchises.admin.view;

import java.util.List;

public record DashboardView(
        long franchises,
        long branches,
        long products,
        long trashed,
        long missingTranslations,
        long databaseDocuments,
        List<AuditRow> recentActivity) {
}
