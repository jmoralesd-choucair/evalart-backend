package com.evalart.franchises.admin.form;

import com.evalart.franchises.domain.repository.ProductStockStore;

final class StockRules {

    private StockRules() {
    }

    static int requireValidStock(Integer stock) {
        if (stock == null || stock < 0 || stock > ProductStockStore.MAX_STOCK) {
            throw new InvalidFormException("admin.error.stock-range", ProductStockStore.MAX_STOCK);
        }
        return stock;
    }

    static int requireValidDelta(Integer delta) {
        if (delta == null || delta == 0 || Math.abs((long) delta) > ProductStockStore.MAX_STOCK) {
            throw new InvalidFormException("admin.error.delta-range", ProductStockStore.MAX_STOCK);
        }
        return delta;
    }
}
