package com.evalart.franchises.api.controller;

final class Routes {

    static final String ES = "/api/v1/es";
    static final String EN = "/api/v1/en";

    static final String FRANCHISES_ES = ES + "/franquicias";
    static final String FRANCHISES_EN = EN + "/franchises";
    static final String FRANCHISE_ES = FRANCHISES_ES + "/{franchiseId}";
    static final String FRANCHISE_EN = FRANCHISES_EN + "/{franchiseId}";

    static final String BRANCHES_ES = FRANCHISE_ES + "/sucursales";
    static final String BRANCHES_EN = FRANCHISE_EN + "/branches";
    static final String BRANCH_ES = BRANCHES_ES + "/{branchId}";
    static final String BRANCH_EN = BRANCHES_EN + "/{branchId}";

    static final String PRODUCTS_ES = BRANCH_ES + "/productos";
    static final String PRODUCTS_EN = BRANCH_EN + "/products";
    static final String PRODUCT_ES = PRODUCTS_ES + "/{productId}";
    static final String PRODUCT_EN = PRODUCTS_EN + "/{productId}";

    static final String EVENTS_ES = ES + "/eventos";
    static final String EVENTS_EN = EN + "/events";
    static final String FRANCHISE_EVENTS_ES = FRANCHISE_ES + "/eventos";
    static final String FRANCHISE_EVENTS_EN = FRANCHISE_EN + "/events";

    private Routes() {
    }
}
