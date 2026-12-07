package com.evalart.franchises.service;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLogService;
import com.evalart.franchises.cache.FranchiseCache;
import com.evalart.franchises.domain.exception.ConflictException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.FranchiseRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.event.ChangeEventPublisher;
import com.evalart.franchises.event.EntityChangedEvent;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class FranchiseService {

    static final String ENTITY_TYPE = "Franchise";

    private final FranchiseRepository franchises;
    private final BranchRepository branches;
    private final ProductRepository products;
    private final AuditLogService audit;
    private final FranchiseCache cache;
    private final ChangeEventPublisher events;
    private final Clock clock;

    public FranchiseService(
            FranchiseRepository franchises,
            BranchRepository branches,
            ProductRepository products,
            AuditLogService audit,
            FranchiseCache cache,
            ChangeEventPublisher events,
            Clock clock) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
        this.audit = audit;
        this.cache = cache;
        this.events = events;
        this.clock = clock;
    }

    public Flux<Franchise> findAll() {
        return franchises.findByDeletedAtIsNullOrderByEsNameAsc();
    }

    public Mono<Franchise> findActiveById(String id) {
        return franchises.findByIdAndDeletedAtIsNull(id)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, id)));
    }

    public Mono<Franchise> findIncludingDeleted(String id) {
        return franchises.findById(id).switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, id)));
    }

    public Mono<FranchiseWithBranches> findDetail(String id) {
        return cache.detail(id, loadDetail(id));
    }

    private Mono<FranchiseWithBranches> loadDetail(String id) {
        return findActiveById(id).flatMap(franchise -> Mono.zip(
                        branches.findByFranchiseIdAndDeletedAtIsNullOrderByEsNameAsc(id).collectList(),
                        products.findByFranchiseIdAndDeletedAtIsNull(id).collectList())
                .map(tuple -> assemble(franchise, tuple.getT1(), tuple.getT2())));
    }

    public Mono<Franchise> create(TranslatedName names) {
        return ensureNamesAvailable(names, null)
                .then(Mono.fromSupplier(() -> Franchise.create(names, clock.instant())))
                .flatMap(franchises::save)
                .flatMap(saved -> audit.record(AuditAction.CREATE, ENTITY_TYPE, saved.id(), saved.esName(),
                        NameRules.created(saved.names())).thenReturn(saved))
                .flatMap(saved -> afterChange(AuditAction.CREATE, saved));
    }

    public Mono<Franchise> rename(String id, TranslatedName names) {
        return findActiveById(id).flatMap(current -> ensureNamesAvailable(names, current.names())
                .then(Mono.defer(() -> franchises.save(current.renamed(names, clock.instant()))))
                .flatMap(saved -> audit.record(AuditAction.UPDATE, ENTITY_TYPE, saved.id(), saved.esName(),
                        NameRules.namesChange(current.names(), saved.names())).thenReturn(saved))
                .flatMap(saved -> afterChange(AuditAction.UPDATE, saved)));
    }

    public Mono<Void> delete(String id) {
        return findActiveById(id).flatMap(franchise -> {
            Instant deletedAt = clock.instant();
            return softDelete(franchise, deletedAt)
                    .map(saved -> EntityChangedEvent.of(AuditAction.DELETE, saved, deletedAt))
                    .concatWith(deleteBranches(id, deletedAt))
                    .concatWith(deleteProducts(id, deletedAt))
                    .collectList()
                    .flatMap(changes -> publishAfterEviction(id, changes));
        });
    }

    public Mono<Franchise> restore(String id) {
        return franchises.findById(id)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, id)))
                .filter(Franchise::isDeleted)
                .switchIfEmpty(Mono.error(() -> ConflictException.notDeleted(ENTITY_TYPE, id)))
                .flatMap(franchise -> ensureNamesAvailable(franchise.names(), null)
                        .then(Mono.fromSupplier(clock::instant))
                        .flatMap(now -> {
                            Instant deletedAt = franchise.deletedAt();
                            return franchises.save(franchise.restored(now))
                                    .flatMap(saved -> audit.record(AuditAction.RESTORE, ENTITY_TYPE, saved.id(),
                                            saved.esName(), NameRules.deletedAt(deletedAt.toString(), null))
                                            .thenReturn(saved))
                                    .flatMap(saved -> Mono.just(EntityChangedEvent.of(AuditAction.RESTORE, saved, now))
                                            .concatWith(restoreBranches(id, deletedAt, now))
                                            .concatWith(restoreProducts(id, deletedAt, now))
                                            .collectList()
                                            .flatMap(changes -> publishAfterEviction(id, changes))
                                            .thenReturn(saved));
                        }));
    }

    private FranchiseWithBranches assemble(Franchise franchise, List<Branch> franchiseBranches, List<Product> franchiseProducts) {
        Map<String, List<Product>> productsByBranch = franchiseProducts.stream()
                .sorted(Comparator.comparing(Product::esName))
                .collect(Collectors.groupingBy(Product::branchId));
        List<BranchWithProducts> tree = franchiseBranches.stream()
                .map(branch -> new BranchWithProducts(branch, productsByBranch.getOrDefault(branch.id(), List.of())))
                .toList();
        return new FranchiseWithBranches(franchise, tree);
    }

    private Mono<Franchise> softDelete(Franchise franchise, Instant deletedAt) {
        return franchises.save(franchise.deletedAt(deletedAt))
                .flatMap(saved -> audit.record(AuditAction.DELETE, ENTITY_TYPE, saved.id(), saved.esName(),
                        NameRules.deletedAt(null, deletedAt.toString())).thenReturn(saved));
    }

    private Flux<EntityChangedEvent> deleteBranches(String franchiseId, Instant deletedAt) {
        return branches.findByFranchiseIdAndDeletedAtIsNullOrderByEsNameAsc(franchiseId)
                .concatMap(branch -> branches.save(branch.deletedAt(deletedAt))
                        .flatMap(saved -> audit.record(AuditAction.DELETE, BranchService.ENTITY_TYPE, saved.id(),
                                saved.esName(), NameRules.deletedAt(null, deletedAt.toString())).thenReturn(saved))
                        .map(saved -> EntityChangedEvent.of(AuditAction.DELETE, saved, deletedAt)));
    }

    private Flux<EntityChangedEvent> deleteProducts(String franchiseId, Instant deletedAt) {
        return products.findByFranchiseIdAndDeletedAtIsNull(franchiseId)
                .concatMap(product -> products.save(product.deletedAt(deletedAt))
                        .flatMap(saved -> audit.record(AuditAction.DELETE, ProductService.ENTITY_TYPE, saved.id(),
                                saved.esName(), NameRules.deletedAt(null, deletedAt.toString())).thenReturn(saved))
                        .map(saved -> EntityChangedEvent.of(AuditAction.DELETE, saved, deletedAt)));
    }

    private Flux<EntityChangedEvent> restoreBranches(String franchiseId, Instant deletedAt, Instant now) {
        return branches.findByFranchiseIdAndDeletedAt(franchiseId, deletedAt)
                .concatMap(branch -> branches.save(branch.restored(now))
                        .flatMap(saved -> audit.record(AuditAction.RESTORE, BranchService.ENTITY_TYPE, saved.id(),
                                saved.esName(), NameRules.deletedAt(deletedAt.toString(), null)).thenReturn(saved))
                        .map(saved -> EntityChangedEvent.of(AuditAction.RESTORE, saved, now)));
    }

    private Flux<EntityChangedEvent> restoreProducts(String franchiseId, Instant deletedAt, Instant now) {
        return products.findByFranchiseIdAndDeletedAt(franchiseId, deletedAt)
                .concatMap(product -> products.save(product.restored(now))
                        .flatMap(saved -> audit.record(AuditAction.RESTORE, ProductService.ENTITY_TYPE, saved.id(),
                                saved.esName(), NameRules.deletedAt(deletedAt.toString(), null)).thenReturn(saved))
                        .map(saved -> EntityChangedEvent.of(AuditAction.RESTORE, saved, now)));
    }

    private Mono<Franchise> afterChange(AuditAction action, Franchise saved) {
        return publishAfterEviction(saved.id(), List.of(EntityChangedEvent.of(action, saved, clock.instant())))
                .thenReturn(saved);
    }

    private Mono<Void> publishAfterEviction(String franchiseId, List<EntityChangedEvent> changes) {
        return cache.evict(franchiseId).then(Mono.defer(() -> events.publishAll(changes)));
    }

    private Mono<Void> ensureNamesAvailable(TranslatedName names, TranslatedName current) {
        return NameRules.ensureAvailable(ENTITY_TYPE,
                franchises::existsByEsNameIgnoreCaseAndDeletedAtIsNull,
                franchises::existsByEnNameIgnoreCaseAndDeletedAtIsNull,
                names, current);
    }
}
