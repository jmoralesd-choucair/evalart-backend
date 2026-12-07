package com.evalart.franchises.admin.view;

public enum TranslationType {
    FRANCHISES("Franchise"),
    BRANCHES("Branch"),
    PRODUCTS("Product");

    private final String entityType;

    TranslationType(String entityType) {
        this.entityType = entityType;
    }

    public String entityType() {
        return entityType;
    }

    public String slug() {
        return name().toLowerCase();
    }

    public static TranslationType fromSlug(String slug) {
        for (TranslationType type : values()) {
            if (type.slug().equalsIgnoreCase(slug)) {
                return type;
            }
        }
        return FRANCHISES;
    }
}
