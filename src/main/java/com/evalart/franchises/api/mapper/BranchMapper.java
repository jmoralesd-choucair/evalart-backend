package com.evalart.franchises.api.mapper;

import com.evalart.franchises.api.dto.BranchDetailResponse;
import com.evalart.franchises.api.dto.BranchResponse;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.service.BranchWithProducts;

public final class BranchMapper {

    private BranchMapper() {
    }

    public static BranchResponse toResponse(Branch branch, Language language) {
        return new BranchResponse(branch.id(), branch.franchiseId(), branch.nameIn(language), branch.esName(),
                branch.enName(), branch.createdAt(), branch.updatedAt());
    }

    public static BranchDetailResponse toDetailResponse(BranchWithProducts detail, Language language) {
        Branch branch = detail.branch();
        return new BranchDetailResponse(branch.id(), branch.franchiseId(), branch.nameIn(language), branch.esName(),
                branch.enName(), branch.createdAt(), branch.updatedAt(),
                detail.products().stream().map(product -> ProductMapper.toResponse(product, language)).toList());
    }
}
