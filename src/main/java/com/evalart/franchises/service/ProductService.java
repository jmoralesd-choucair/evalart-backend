package com.evalart.franchises.service;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLogService;
import com.evalart.franchises.domain.exception.ConflictException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Clock;
import java.util.Map;
import java.util.Comparator;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ProductService {

    static final String ENTITY_TYPE = "Product";

    private static final Comparator<Product> HIGHEST_STOCK_THEN_NAME =
            Comparator.comparingInt(Product::stock).reversed().thenComparing(Product::esName);

    private final BranchService branchService;
    private final FranchiseService franchiseService;
    private final ProductRepository products;
    private final AuditLogService audit;
    private final Clock clock;

    public ProductService(
            BranchService branchService,
            FranchiseService franchiseService,
            ProductRepository products,
            AuditLogService audit,
            Clock clock) {
        this.branchService = branchService;
        this.franchiseService = franchiseService;
        this.products = products;
        this.audit = audit;
        this.clock = clock;
    }

    public Flux<Product> findAll(String franchiseId, String branchId) {
        return branchService.findActiveById(franchiseId, branchId)
                .thenMany(products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc(branchId));
    }

    public Mono<Product> findActiveById(String franchiseId, String branchId, String productId) {
        return branchService.findActiveById(franchiseId, branchId)
                .then(products.findByIdAndBranchIdAndDeletedAtIsNull(productId, branchId))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, productId)));
    }

    public Mono<Product> create(String franchiseId, String branchId, TranslatedName names, int stock) {
        return branchService.findActiveById(franchiseId, branchId)
                .then(ensureNamesAvailable(branchId, names, null))
                .then(Mono.fromSupplier(() -> Product.create(franchiseId, branchId, names, stock, clock.instant())))
                .flatMap(products::save)
                .flatMap(saved -> {
                    Map<String, Object> changes = NameRules.created(saved.names());
                    changes.put("stock", Map.of("from", 0, "to", saved.stock()));
                    return audit.record(AuditAction.CREATE, ENTITY_TYPE, saved.id(), saved.esName(), changes)
                            .thenReturn(saved);
                });
    }

    public Mono<Product> rename(String franchiseId, String branchId, String productId, TranslatedName names) {
        return findActiveById(franchiseId, branchId, productId).flatMap(current -> ensureNamesAvailable(branchId, names, current.names())
                .then(Mono.defer(() -> products.save(current.renamed(names, clock.instant()))))
                .flatMap(saved -> audit.record(AuditAction.UPDATE, ENTITY_TYPE, saved.id(), saved.esName(),
                        NameRules.namesChange(current.names(), saved.names())).thenReturn(saved)));
    }

    public Mono<Product> updateStock(String franchiseId, String branchId, String productId, int stock) {
        return findActiveById(franchiseId, branchId, productId)
                .flatMap(current -> products.save(current.withStock(stock, clock.instant()))
                        .flatMap(saved -> audit.record(AuditAction.UPDATE, ENTITY_TYPE, saved.id(), saved.esName(),
                                Map.of("stock", Map.of("from", current.stock(), "to", saved.stock())))
                                .thenReturn(saved)));
    }

    public Mono<Void> delete(String franchiseId, String branchId, String productId) {
        return findActiveById(franchiseId, branchId, productId)
                .flatMap(product -> {
                    var deletedAt = clock.instant();
                    return products.save(product.deletedAt(deletedAt))
                            .flatMap(saved -> audit.record(AuditAction.DELETE, ENTITY_TYPE, saved.id(),
                                    saved.esName(), NameRules.deletedAt(null, deletedAt.toString())));
                })
                .then();
    }

    public Mono<Product> restore(String franchiseId, String branchId, String productId) {
        return branchService.findActiveById(franchiseId, branchId)
                .then(products.findByIdAndBranchId(productId, branchId))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, productId)))
                .filter(Product::isDeleted)
                .switchIfEmpty(Mono.error(() -> ConflictException.notDeleted(ENTITY_TYPE, productId)))
                .flatMap(product -> ensureNamesAvailable(branchId, product.names(), null)
                        .then(products.save(product.restored(clock.instant())))
                        .flatMap(saved -> audit.record(AuditAction.RESTORE, ENTITY_TYPE, saved.id(), saved.esName(),
                                NameRules.deletedAt(product.deletedAt().toString(), null))
                                .thenReturn(saved)));
    }

    public Flux<TopStockProduct> findTopStockPerBranch(String franchiseId) {
        return franchiseService.findActiveById(franchiseId)
                .thenMany(branchService.findAll(franchiseId))
                .flatMapSequential(branch -> topProductOf(branch).flux());
    }

    private Mono<TopStockProduct> topProductOf(Branch branch) {
        return products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc(branch.id())
                .sort(HIGHEST_STOCK_THEN_NAME)
                .next()
                .map(product -> new TopStockProduct(branch, product));
    }

    private Mono<Void> ensureNamesAvailable(String branchId, TranslatedName names, TranslatedName current) {
        return NameRules.ensureAvailable(ENTITY_TYPE,
                name -> products.existsByBranchIdAndEsNameIgnoreCaseAndDeletedAtIsNull(branchId, name),
                name -> products.existsByBranchIdAndEnNameIgnoreCaseAndDeletedAtIsNull(branchId, name),
                names, current);
    }
}
