package com.evalart.franchises.admin.form;

public record StockForm(Integer stock, Long version) {

    public int validStock() {
        return StockRules.requireValidStock(stock);
    }
}
