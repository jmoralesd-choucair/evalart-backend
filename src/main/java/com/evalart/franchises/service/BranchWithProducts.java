package com.evalart.franchises.service;

import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Product;
import java.util.List;

public record BranchWithProducts(Branch branch, List<Product> products) {
}
