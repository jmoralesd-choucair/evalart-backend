package com.evalart.franchises.admin.view;

import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.FranchiseRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.service.TranslationAuditService;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class DashboardService {

    private static final PageParams LAST_TEN = new PageParams(0, 10);

    private final FranchiseRepository franchises;
    private final BranchRepository branches;
    private final ProductRepository products;
    private final TranslationAuditService translations;
    private final AuditQueryService audit;

    public DashboardService(
            FranchiseRepository franchises,
            BranchRepository branches,
            ProductRepository products,
            TranslationAuditService translations,
            AuditQueryService audit) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
        this.translations = translations;
        this.audit = audit;
    }

    public Mono<DashboardView> build() {
        Mono<Long> trashed = Mono.zip(
                        franchises.countByDeletedAtIsNotNull(),
                        branches.countByDeletedAtIsNotNull(),
                        products.countByDeletedAtIsNotNull())
                .map(counts -> counts.getT1() + counts.getT2() + counts.getT3());
        return Mono.zip(
                        franchises.countByDeletedAtIsNull(),
                        branches.countByDeletedAtIsNull(),
                        products.countByDeletedAtIsNull(),
                        trashed,
                        translations.countMissing(),
                        audit.search(new AuditFilter(null, null, null, null), LAST_TEN))
                .map(data -> new DashboardView(
                        data.getT1(), data.getT2(), data.getT3(), data.getT4(), data.getT5().total(),
                        data.getT1() + data.getT2() + data.getT3() + data.getT4() + data.getT6().total(),
                        data.getT6().items()));
    }
}
