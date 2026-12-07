package com.evalart.franchises.service;

import com.evalart.franchises.domain.model.Franchise;
import java.util.List;

public record FranchiseWithBranches(Franchise franchise, List<BranchWithProducts> branches) {
}
