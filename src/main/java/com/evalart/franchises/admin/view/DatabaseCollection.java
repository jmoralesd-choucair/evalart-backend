package com.evalart.franchises.admin.view;

import java.util.Arrays;
import java.util.Optional;

public enum DatabaseCollection {

    FRANCHISES("franchises", true),
    BRANCHES("branches", true),
    PRODUCTS("products", true),
    AUDIT_LOGS("audit_logs", false);

    private final String collectionName;
    private final boolean softDeletable;

    DatabaseCollection(String collectionName, boolean softDeletable) {
        this.collectionName = collectionName;
        this.softDeletable = softDeletable;
    }

    public String collectionName() {
        return collectionName;
    }

    public boolean softDeletable() {
        return softDeletable;
    }

    public static Optional<DatabaseCollection> fromName(String name) {
        return Arrays.stream(values()).filter(collection -> collection.collectionName.equals(name)).findFirst();
    }
}
