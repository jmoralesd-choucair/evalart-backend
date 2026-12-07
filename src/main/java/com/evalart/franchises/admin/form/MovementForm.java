package com.evalart.franchises.admin.form;

public record MovementForm(Integer delta) {

    public int validDelta() {
        return StockRules.requireValidDelta(delta);
    }
}
