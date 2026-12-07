package com.evalart.franchises.api.mapper;

import com.evalart.franchises.api.dto.FranchiseDetailResponse;
import com.evalart.franchises.api.dto.FranchiseResponse;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.i18n.Language;
import com.evalart.franchises.service.FranchiseWithBranches;

public final class FranchiseMapper {

    private FranchiseMapper() {
    }

    public static FranchiseResponse toResponse(Franchise franchise, Language language) {
        return new FranchiseResponse(franchise.id(), franchise.nameIn(language), franchise.esName(), franchise.enName(),
                franchise.createdAt(), franchise.updatedAt());
    }

    public static FranchiseDetailResponse toDetailResponse(FranchiseWithBranches detail, Language language) {
        Franchise franchise = detail.franchise();
        return new FranchiseDetailResponse(franchise.id(), franchise.nameIn(language), franchise.esName(),
                franchise.enName(), franchise.createdAt(), franchise.updatedAt(),
                detail.branches().stream().map(branch -> BranchMapper.toDetailResponse(branch, language)).toList());
    }
}
