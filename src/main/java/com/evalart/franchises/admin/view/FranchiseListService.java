package com.evalart.franchises.admin.view;

import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.service.FranchiseService;
import java.util.Locale;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class FranchiseListService {

    private final FranchiseService franchiseService;
    private final BranchRepository branches;

    public FranchiseListService(FranchiseService franchiseService, BranchRepository branches) {
        this.franchiseService = franchiseService;
        this.branches = branches;
    }

    public Mono<PageView<FranchiseRow>> search(String query, PageParams params) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return franchiseService.findAll()
                .filter(franchise -> needle.isEmpty() || matches(franchise, needle))
                .collectList()
                .map(all -> PageView.slice(all, params))
                .flatMap(this::withBranchCounts);
    }

    private Mono<PageView<FranchiseRow>> withBranchCounts(PageView<Franchise> page) {
        return Flux.fromIterable(page.items())
                .concatMap(franchise -> branches.countByFranchiseIdAndDeletedAtIsNull(franchise.id())
                        .map(count -> new FranchiseRow(franchise, count)))
                .collectList()
                .map(rows -> new PageView<>(rows, page.page(), page.size(), page.total()));
    }

    private boolean matches(Franchise franchise, String needle) {
        return franchise.esName().toLowerCase(Locale.ROOT).contains(needle)
                || (franchise.enName() != null && franchise.enName().toLowerCase(Locale.ROOT).contains(needle));
    }
}
