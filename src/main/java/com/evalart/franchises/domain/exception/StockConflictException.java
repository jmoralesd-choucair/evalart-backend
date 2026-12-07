package com.evalart.franchises.domain.exception;

import java.util.Map;

public class StockConflictException extends DomainException {

    private final int currentStock;
    private final long currentVersion;

    public StockConflictException(int currentStock, long currentVersion) {
        super("error.stock-conflict",
                "Stock was modified by another user; current value %d".formatted(currentStock), currentStock);
        this.currentStock = currentStock;
        this.currentVersion = currentVersion;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("currentStock", currentStock, "currentVersion", currentVersion);
    }
}
