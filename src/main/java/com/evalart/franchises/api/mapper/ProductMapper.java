package com.evalart.franchises.api.mapper;

import com.evalart.franchises.api.dto.ProductResponse;
import com.evalart.franchises.api.dto.TopStockProductResponse;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.service.TopStockProduct;

public final class ProductMapper {

    private ProductMapper() {
    }

    public static ProductResponse toResponse(Product product, Language language) {
        return new ProductResponse(product.id(), product.branchId(), product.nameIn(language), product.esName(),
                product.enName(), product.stock(), product.version(), product.createdAt(), product.updatedAt());
    }

    public static TopStockProductResponse toTopStockResponse(TopStockProduct top, Language language) {
        return new TopStockProductResponse(top.branch().id(), top.branch().nameIn(language), top.product().id(),
                top.product().nameIn(language), top.product().stock());
    }
}
