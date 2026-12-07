package com.evalart.franchises.admin.view;

import java.util.List;

public record DashboardView(
        long franchises,
        long branches,
        long products,
        long trashed,
        long missingTranslations,
        List<AuditRow> recentActivity) {
}
