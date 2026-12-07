package com.evalart.franchises.domain.exception;

import java.util.Map;

public class InsufficientStockException extends DomainException {

    private final int available;
    private final int requested;

    public InsufficientStockException(int available, int requested) {
        super("error.insufficient-stock",
                "Insufficient stock: only %d units available, %d requested".formatted(available, requested),
                available, requested);
        this.available = available;
        this.requested = requested;
    }

    public int available() {
        return available;
    }

    public int requested() {
        return requested;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("available", available, "requested", requested);
    }
}
