package com.evalart.franchises.service;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLogService;
import com.evalart.franchises.cache.FranchiseCache;
import com.evalart.franchises.domain.exception.ConflictException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.event.ChangeEventPublisher;
import com.evalart.franchises.event.EntityChangedEvent;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class BranchService {

    static final String ENTITY_TYPE = "Branch";

    private final FranchiseService franchiseService;
    private final BranchRepository branches;
    private final ProductRepository products;
    private final AuditLogService audit;
    private final FranchiseCache cache;
    private final ChangeEventPublisher events;
    private final Clock clock;

    public BranchService(
            FranchiseService franchiseService,
            BranchRepository branches,
            ProductRepository products,
            AuditLogService audit,
            FranchiseCache cache,
            ChangeEventPublisher events,
            Clock clock) {
        this.franchiseService = franchiseService;
        this.branches = branches;
        this.products = products;
        this.audit = audit;
        this.cache = cache;
        this.events = events;
        this.clock = clock;
    }

    public Flux<Branch> findAll(String franchiseId) {
        return franchiseService.findActiveById(franchiseId)
                .thenMany(branches.findByFranchiseIdAndDeletedAtIsNullOrderByEsNameAsc(franchiseId));
    }

    public Mono<Branch> findIncludingDeleted(String franchiseId, String branchId) {
        return franchiseService.findIncludingDeleted(franchiseId)
                .then(branches.findByIdAndFranchiseId(branchId, franchiseId))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, branchId)));
    }

    public Mono<Branch> findActiveById(String franchiseId, String branchId) {
        return franchiseService.findActiveById(franchiseId)
                .then(branches.findByIdAndFranchiseIdAndDeletedAtIsNull(branchId, franchiseId))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, branchId)));
    }

    public Mono<BranchWithProducts> findDetail(String franchiseId, String branchId) {
        return findActiveById(franchiseId, branchId)
                .flatMap(branch -> products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc(branchId)
                        .collectList()
                        .map(branchProducts -> new BranchWithProducts(branch, branchProducts)));
    }

    public Mono<Branch> create(String franchiseId, TranslatedName names) {
        return franchiseService.findActiveById(franchiseId)
                .then(ensureNamesAvailable(franchiseId, names, null))
                .then(Mono.fromSupplier(() -> Branch.create(franchiseId, names, clock.instant())))
                .flatMap(branches::save)
                .flatMap(saved -> audit.record(AuditAction.CREATE, ENTITY_TYPE, saved.id(), saved.esName(),
                        NameRules.created(saved.names())).thenReturn(saved))
                .flatMap(saved -> afterChange(AuditAction.CREATE, saved));
    }

    public Mono<Branch> rename(String franchiseId, String branchId, TranslatedName names) {
        return findActiveById(franchiseId, branchId).flatMap(current -> ensureNamesAvailable(franchiseId, names, current.names())
                .then(Mono.defer(() -> branches.save(current.renamed(names, clock.instant()))))
                .flatMap(saved -> audit.record(AuditAction.UPDATE, ENTITY_TYPE, saved.id(), saved.esName(),
                        NameRules.namesChange(current.names(), saved.names())).thenReturn(saved))
                .flatMap(saved -> afterChange(AuditAction.UPDATE, saved)));
    }

    public Mono<Void> delete(String franchiseId, String branchId) {
        return findActiveById(franchiseId, branchId).flatMap(branch -> {
            Instant deletedAt = clock.instant();
            return branches.save(branch.deletedAt(deletedAt))
                    .flatMap(saved -> audit.record(AuditAction.DELETE, ENTITY_TYPE, saved.id(), saved.esName(),
                            NameRules.deletedAt(null, deletedAt.toString())).thenReturn(saved))
                    .map(saved -> EntityChangedEvent.of(AuditAction.DELETE, saved, deletedAt))
                    .concatWith(deleteProducts(branchId, deletedAt))
                    .collectList()
                    .flatMap(changes -> publishAfterEviction(franchiseId, changes));
        });
    }

    public Mono<Branch> restore(String franchiseId, String branchId) {
        return franchiseService.findIncludingDeleted(franchiseId)
                .filter(franchise -> !franchise.isDeleted())
                .switchIfEmpty(Mono.error(() -> ConflictException.parentDeleted(ENTITY_TYPE, FranchiseService.ENTITY_TYPE, franchiseId)))
                .then(branches.findByIdAndFranchiseId(branchId, franchiseId))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(ENTITY_TYPE, branchId)))
                .filter(Branch::isDeleted)
                .switchIfEmpty(Mono.error(() -> ConflictException.notDeleted(ENTITY_TYPE, branchId)))
                .flatMap(branch -> ensureNamesAvailable(franchiseId, branch.names(), null)
                        .then(Mono.fromSupplier(clock::instant))
                        .flatMap(now -> {
                            Instant deletedAt = branch.deletedAt();
                            return branches.save(branch.restored(now))
                                    .flatMap(saved -> audit.record(AuditAction.RESTORE, ENTITY_TYPE, saved.id(),
                                            saved.esName(), NameRules.deletedAt(deletedAt.toString(), null))
                                            .thenReturn(saved))
                                    .flatMap(saved -> Mono.just(EntityChangedEvent.of(AuditAction.RESTORE, saved, now))
                                            .concatWith(restoreProducts(branchId, deletedAt, now))
                                            .collectList()
                                            .flatMap(changes -> publishAfterEviction(franchiseId, changes))
                                            .thenReturn(saved));
                        }));
    }

    private Flux<EntityChangedEvent> deleteProducts(String branchId, Instant deletedAt) {
        return products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc(branchId)
                .concatMap(product -> products.save(product.deletedAt(deletedAt))
                        .flatMap(saved -> audit.record(AuditAction.DELETE, ProductService.ENTITY_TYPE, saved.id(),
                                saved.esName(), NameRules.deletedAt(null, deletedAt.toString())).thenReturn(saved))
                        .map(saved -> EntityChangedEvent.of(AuditAction.DELETE, saved, deletedAt)));
    }

    private Flux<EntityChangedEvent> restoreProducts(String branchId, Instant deletedAt, Instant now) {
        return products.findByBranchIdAndDeletedAt(branchId, deletedAt)
                .concatMap(product -> products.save(product.restored(now))
                        .flatMap(saved -> audit.record(AuditAction.RESTORE, ProductService.ENTITY_TYPE, saved.id(),
                                saved.esName(), NameRules.deletedAt(deletedAt.toString(), null)).thenReturn(saved))
                        .map(saved -> EntityChangedEvent.of(AuditAction.RESTORE, saved, now)));
    }

    private Mono<Branch> afterChange(AuditAction action, Branch saved) {
        return publishAfterEviction(saved.franchiseId(), List.of(EntityChangedEvent.of(action, saved, clock.instant())))
                .thenReturn(saved);
    }

    private Mono<Void> publishAfterEviction(String franchiseId, List<EntityChangedEvent> changes) {
        return cache.evict(franchiseId).then(Mono.defer(() -> events.publishAll(changes)));
    }

    private Mono<Void> ensureNamesAvailable(String franchiseId, TranslatedName names, TranslatedName current) {
        return NameRules.ensureAvailable(ENTITY_TYPE,
                name -> branches.existsByFranchiseIdAndEsNameIgnoreCaseAndDeletedAtIsNull(franchiseId, name),
                name -> branches.existsByFranchiseIdAndEnNameIgnoreCaseAndDeletedAtIsNull(franchiseId, name),
                names, current);
    }
}
