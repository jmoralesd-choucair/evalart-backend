package com.evalart.franchises.admin.view;

import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class DeleteImpactService {

    private final BranchRepository branches;
    private final ProductRepository products;

    public DeleteImpactService(BranchRepository branches, ProductRepository products) {
        this.branches = branches;
        this.products = products;
    }

    public Mono<DeleteImpact> ofFranchise(String franchiseId) {
        return Mono.zip(
                        branches.countByFranchiseIdAndDeletedAtIsNull(franchiseId),
                        products.countByFranchiseIdAndDeletedAtIsNull(franchiseId))
                .map(counts -> new DeleteImpact(counts.getT1(), counts.getT2()));
    }

    public Mono<DeleteImpact> ofBranch(String branchId) {
        return products.countByBranchIdAndDeletedAtIsNull(branchId).map(count -> new DeleteImpact(0, count));
    }
}
