package com.evalart.franchises.admin.view;

import java.util.List;

public record TranslationPage(
        List<Summary> summaries,
        TranslationType type,
        boolean onlyMissing,
        PageView<Row> rows) {

    public record Summary(TranslationType type, long total, long missing, int translatedPercent) {
    }

    public record Row(String id, String franchiseId, String branchId, String esName, String enName, String context) {
    }
}
