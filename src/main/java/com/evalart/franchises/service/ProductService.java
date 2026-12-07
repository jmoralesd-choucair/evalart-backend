package com.evalart.franchises.service;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLogService;
import com.evalart.franchises.cache.FranchiseCache;
import com.evalart.franchises.domain.exception.ConflictException;
import com.evalart.franchises.domain.exception.InsufficientStockException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.domain.exception.StockConflictException;
import com.evalart.franchises.domain.exception.StockLimitExceededException;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.domain.repository.ProductStockStore;
import com.evalart.franchises.event.ChangeEventPublisher;
import com.evalart.franchises.event.EntityChangedEvent;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Clock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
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
    private final ProductStockStore stockStore;
    private final AuditLogService audit;
    private final FranchiseCache cache;
    private final ChangeEventPublisher events;
    private final Clock clock;

    public ProductService(
            BranchService branchService,
            FranchiseService franchiseService,
            ProductRepository products,
            ProductStockStore stockStore,
            AuditLogService audit,
            FranchiseCache cache,
            ChangeEventPublisher events,
            Clock clock) {
        this.branchService = branchService;
        this.franchiseService = franchiseService;
        this.products = products;
        this.stockStore = stockStore;
        this.audit = audit;
        this.cache = cache;
        this.events = events;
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
                            .then(afterChange(AuditAction.CREATE, saved));
                });
    }

    public Mono<Product> rename(String franchiseId, String branchId, String productId, TranslatedName names) {
        return findActiveById(franchiseId, branchId, productId).flatMap(current -> ensureNamesAvailable(branchId, names, current.names())
                .then(Mono.defer(() -> products.save(current.renamed(names, clock.instant()))))
                .flatMap(saved -> audit.record(AuditAction.UPDATE, ENTITY_TYPE, saved.id(), saved.esName(),
                        NameRules.namesChange(current.names(), saved.names())).thenReturn(saved))
                .flatMap(saved -> afterChange(AuditAction.UPDATE, saved)));
    }

    public Mono<Product> updateStock(
            String franchiseId, String branchId, String productId, int stock, Long expectedVersion) {
        return findActiveById(franchiseId, branchId, productId)
                .flatMap(current -> stockStore.setStock(franchiseId, branchId, productId, stock, expectedVersion, clock.instant())
                        .switchIfEmpty(Mono.defer(() -> failStockWrite(franchiseId, branchId, productId)))
                        .flatMap(saved -> onStockChanged(current.stock(), saved)));
    }

    public Mono<Product> moveStock(String franchiseId, String branchId, String productId, int delta) {
        return stockStore.applyDelta(franchiseId, branchId, productId, delta, clock.instant())
                .flatMap(saved -> onStockChanged(saved.stock() - delta, saved))
                .switchIfEmpty(Mono.defer(() -> rejectMovement(franchiseId, branchId, productId, delta)));
    }

    private Mono<Product> failStockWrite(String franchiseId, String branchId, String productId) {
        return findActiveProductOrNotFound(franchiseId, branchId, productId)
                .flatMap(current -> Mono.<Product>error(new StockConflictException(current.stock(), current.version())));
    }

    private Mono<Product> rejectMovement(String franchiseId, String branchId, String productId, int delta) {
        return findActiveProductOrNotFound(franchiseId, branchId, productId)
                .flatMap(current -> {
                    RuntimeException rejection = delta < 0 || current.stock() + delta <= ProductStockStore.MAX_STOCK
                            ? new InsufficientStockException(current.stock(), -delta)
                            : new StockLimitExceededException(current.stock(), delta, ProductStockStore.MAX_STOCK);
                    Map<String, Object> details = new HashMap<>();
                    details.put("requested", delta);
                    details.put("available", current.stock());
                    return audit.record(AuditAction.STOCK_REJECTED, ENTITY_TYPE, current.id(), current.esName(), details)
                            .then(Mono.<Product>error(rejection));
                });
    }

    private Mono<Product> findActiveProductOrNotFound(String franchiseId, String branchId, String productId) {
        return products.findByIdAndBranchId(productId, branchId)
                .filter(product -> !product.isDeleted() && franchiseId.equals(product.franchiseId()))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, productId)));
    }

    // Single place that runs after every successful stock write; cache eviction and events attach here.
    private Mono<Product> onStockChanged(int previousStock, Product saved) {
        return audit.record(AuditAction.UPDATE, ENTITY_TYPE, saved.id(), saved.esName(),
                        Map.of("stock", Map.of("from", previousStock, "to", saved.stock())))
                .then(afterChange(AuditAction.UPDATE, saved));
    }

    private Mono<Product> afterChange(AuditAction action, Product saved) {
        return cache.evict(saved.franchiseId())
                .then(Mono.defer(() -> events.publish(EntityChangedEvent.of(action, saved, clock.instant()))))
                .thenReturn(saved);
    }

    public Mono<Void> delete(String franchiseId, String branchId, String productId) {
        return findActiveById(franchiseId, branchId, productId)
                .flatMap(product -> {
                    var deletedAt = clock.instant();
                    return products.save(product.deletedAt(deletedAt))
                            .flatMap(saved -> audit.record(AuditAction.DELETE, ENTITY_TYPE, saved.id(),
                                    saved.esName(), NameRules.deletedAt(null, deletedAt.toString()))
                                    .then(afterChange(AuditAction.DELETE, saved)));
                })
                .then();
    }

    public Mono<Product> restore(String franchiseId, String branchId, String productId) {
        return branchService.findIncludingDeleted(franchiseId, branchId)
                .filter(branch -> !branch.isDeleted())
                .switchIfEmpty(Mono.error(() -> ConflictException.parentDeleted(ENTITY_TYPE, BranchService.ENTITY_TYPE, branchId)))
                .then(products.findByIdAndBranchId(productId, branchId))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, productId)))
                .filter(Product::isDeleted)
                .switchIfEmpty(Mono.error(() -> ConflictException.notDeleted(ENTITY_TYPE, productId)))
                .flatMap(product -> ensureNamesAvailable(branchId, product.names(), null)
                        .then(products.save(product.restored(clock.instant())))
                        .flatMap(saved -> audit.record(AuditAction.RESTORE, ENTITY_TYPE, saved.id(), saved.esName(),
                                NameRules.deletedAt(product.deletedAt().toString(), null))
                                .then(afterChange(AuditAction.RESTORE, saved))));
    }

    public Flux<TopStockProduct> findTopStockPerBranch(String franchiseId) {
        return cache.topStock(franchiseId, loadTopStock(franchiseId)).flatMapMany(Flux::fromIterable);
    }

    private Mono<List<TopStockProduct>> loadTopStock(String franchiseId) {
        return franchiseService.findActiveById(franchiseId)
                .thenMany(branchService.findAll(franchiseId))
                .flatMapSequential(branch -> topProductOf(branch).flux())
                .collectList();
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
