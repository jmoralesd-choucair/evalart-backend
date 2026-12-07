package com.evalart.franchises.admin.form;

import com.evalart.franchises.i18n.TranslatedName;

public record ProductForm(String esName, String enName, Integer stock) {

    public TranslatedName toNames() {
        return new NamesForm(esName, enName).toNames();
    }

    public int initialStock() {
        if (stock == null) {
            return 0;
        }
        return StockRules.requireValidStock(stock);
    }
}
