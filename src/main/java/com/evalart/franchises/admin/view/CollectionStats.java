package com.evalart.franchises.admin.view;

import java.util.List;

public record CollectionStats(
        String name,
        boolean softDeletable,
        long total,
        long active,
        long trashed,
        Long dataSize,
        Long storageSize,
        List<IndexRow> indexes) {
}
