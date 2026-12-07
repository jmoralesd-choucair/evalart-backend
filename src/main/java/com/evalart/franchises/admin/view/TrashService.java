package com.evalart.franchises.admin.view;

import com.evalart.franchises.config.SoftDeleteProperties;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.FranchiseRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.i18n.Language;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class TrashService {

    private static final long SECONDS_PER_DAY = Duration.ofDays(1).toSeconds();

    private final FranchiseRepository franchises;
    private final BranchRepository branches;
    private final ProductRepository products;
    private final SoftDeleteProperties retention;
    private final PanelFormat format;
    private final Clock clock;

    public TrashService(
            FranchiseRepository franchises,
            BranchRepository branches,
            ProductRepository products,
            SoftDeleteProperties retention,
            PanelFormat format,
            Clock clock) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
        this.retention = retention;
        this.format = format;
        this.clock = clock;
    }

    public Mono<List<TrashRow>> list(Language language) {
        return Mono.zip(
                        franchises.findByDeletedAtIsNotNullOrderByDeletedAtDesc().collectList(),
                        branches.findByDeletedAtIsNotNullOrderByDeletedAtDesc().collectList(),
                        products.findByDeletedAtIsNotNullOrderByDeletedAtDesc().collectList())
                .flatMap(trashed -> parentNames(trashed.getT2(), trashed.getT3(), language)
                        .map(parents -> rows(trashed.getT1(), trashed.getT2(), trashed.getT3(), parents, language)));
    }

    private Mono<Map<String, String>> parentNames(List<Branch> trashedBranches, List<Product> trashedProducts, Language language) {
        List<String> franchiseIds = new ArrayList<>(trashedBranches.stream().map(Branch::franchiseId).toList());
        franchiseIds.addAll(trashedProducts.stream().map(Product::franchiseId).toList());
        List<String> branchIds = trashedProducts.stream().map(Product::branchId).toList();
        Mono<Map<String, String>> franchiseNames = franchises.findAllById(franchiseIds)
                .collectMap(Franchise::id, franchise -> franchise.nameIn(language));
        Mono<Map<String, String>> branchNames = branches.findAllById(branchIds)
                .collectMap(Branch::id, branch -> branch.nameIn(language));
        return Mono.zip(franchiseNames, branchNames).map(names -> {
            Map<String, String> merged = new HashMap<>(names.getT1());
            merged.putAll(names.getT2());
            return merged;
        });
    }

    private List<TrashRow> rows(
            List<Franchise> trashedFranchises,
            List<Branch> trashedBranches,
            List<Product> trashedProducts,
            Map<String, String> parents,
            Language language) {
        List<TrashRow> rows = new ArrayList<>();
        trashedFranchises.forEach(franchise -> rows.add(row("Franchise", franchise.id(), franchise.nameIn(language),
                "", franchise.deletedAt(), "/admin/trash/franchises/" + franchise.id() + "/restore")));
        trashedBranches.forEach(branch -> rows.add(row("Branch", branch.id(), branch.nameIn(language),
                parents.getOrDefault(branch.franchiseId(), "?"), branch.deletedAt(),
                "/admin/trash/franchises/" + branch.franchiseId() + "/branches/" + branch.id() + "/restore")));
        trashedProducts.forEach(product -> rows.add(row("Product", product.id(), product.nameIn(language),
                parents.getOrDefault(product.franchiseId(), "?") + " › " + parents.getOrDefault(product.branchId(), "?"),
                product.deletedAt(),
                "/admin/trash/franchises/" + product.franchiseId() + "/branches/" + product.branchId()
                        + "/products/" + product.id() + "/restore")));
        rows.sort(Comparator.comparing(TrashRow::deletedAt).reversed());
        return rows;
    }

    private TrashRow row(String type, String id, String name, String context, Instant deletedAt, String restoreUrl) {
        return new TrashRow(type, id, name, context, format.timestamp(deletedAt), daysRemaining(deletedAt), restoreUrl);
    }

    private long daysRemaining(Instant deletedAt) {
        long remainingSeconds = retention.retention().minus(Duration.between(deletedAt, clock.instant())).toSeconds();
        return Math.max(0, (remainingSeconds + SECONDS_PER_DAY - 1) / SECONDS_PER_DAY);
    }
}
