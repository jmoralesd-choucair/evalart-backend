package com.evalart.franchises.domain.exception;

import java.util.Map;

public class StockLimitExceededException extends DomainException {

    private final int available;
    private final int requested;

    public StockLimitExceededException(int available, int requested, int maxStock) {
        super("error.stock-limit",
                "Stock cannot exceed %d: current %d, requested %d".formatted(maxStock, available, requested),
                available, requested, maxStock);
        this.available = available;
        this.requested = requested;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("available", available, "requested", requested);
    }
}
