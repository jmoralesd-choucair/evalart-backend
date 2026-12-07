package com.evalart.franchises.service;

import static com.evalart.franchises.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLogService;
import com.evalart.franchises.cache.FranchiseCache;
import com.evalart.franchises.event.ChangeEventPublisher;
import com.evalart.franchises.event.EntityChangedEvent;
import com.evalart.franchises.domain.exception.ConflictException;
import com.evalart.franchises.domain.exception.DuplicateNameException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.i18n.TranslatedName;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BranchServiceTest {

    @Mock FranchiseService franchiseService;
    @Mock BranchRepository branches;
    @Mock ProductRepository products;
    @Mock AuditLogService audit;
    @Mock FranchiseCache cache;
    @Mock ChangeEventPublisher events;

    BranchService service;

    @BeforeEach
    void setUp() {
        service = new BranchService(franchiseService, branches, products, audit, cache, events, CLOCK);
        when(events.publish(any())).thenReturn(Mono.empty());
        when(events.publishAll(any())).thenReturn(Mono.empty());
        when(cache.evict(any())).thenReturn(Mono.empty());
        when(franchiseService.findActiveById("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null)));
        when(franchiseService.findIncludingDeleted("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null)));
        when(branches.save(any(Branch.class))).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(products.save(any(Product.class))).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(audit.record(any(), anyString(), any(), any(), any())).thenReturn(Mono.empty());
        when(branches.existsByFranchiseIdAndEsNameIgnoreCaseAndDeletedAtIsNull(anyString(), anyString())).thenReturn(Mono.just(false));
        when(branches.existsByFranchiseIdAndEnNameIgnoreCaseAndDeletedAtIsNull(anyString(), anyString())).thenReturn(Mono.just(false));
    }

    @Test
    void createsBranchInsideActiveFranchise() {
        StepVerifier.create(service.create("f1", TranslatedName.of("Sucursal Centro", "Downtown")))
                .assertNext(branch -> {
                    assertThat(branch.franchiseId()).isEqualTo("f1");
                    assertThat(branch.esName()).isEqualTo("Sucursal Centro");
                    assertThat(branch.enName()).isEqualTo("Downtown");
                })
                .verifyComplete();
        verify(audit).record(eq(AuditAction.CREATE), eq("Branch"), any(), eq("Sucursal Centro"), any());
    }

    @Test
    void createFailsWhenFranchiseIsMissing() {
        when(franchiseService.findActiveById("gone")).thenReturn(Mono.error(new ResourceNotFoundException("Franchise", "gone")));

        StepVerifier.create(service.create("gone", TranslatedName.of("X", null)))
                .expectError(ResourceNotFoundException.class)
                .verify();
    }

    @Test
    void createRejectsDuplicateNameWithinFranchise() {
        when(branches.existsByFranchiseIdAndEsNameIgnoreCaseAndDeletedAtIsNull("f1", "Centro")).thenReturn(Mono.just(true));

        StepVerifier.create(service.create("f1", TranslatedName.of("Centro", null)))
                .expectError(DuplicateNameException.class)
                .verify();
    }

    @Test
    void branchOfAnotherFranchiseIsNotFound() {
        when(branches.findByIdAndFranchiseIdAndDeletedAtIsNull("b9", "f1")).thenReturn(Mono.empty());

        StepVerifier.create(service.findActiveById("f1", "b9")).expectError(ResourceNotFoundException.class).verify();
    }

    @Test
    void deleteCascadesToProductsWithSameTimestamp() {
        when(branches.findByIdAndFranchiseIdAndDeletedAtIsNull("b1", "f1")).thenReturn(Mono.just(branch("b1", "f1", "Centro")));
        when(products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc("b1")).thenReturn(Flux.just(product("p1", "b1", "Burger", 3)));

        StepVerifier.create(service.delete("f1", "b1")).verifyComplete();

        ArgumentCaptor<Product> product = ArgumentCaptor.forClass(Product.class);
        verify(products).save(product.capture());
        assertThat(product.getValue().deletedAt()).isEqualTo(NOW);
        InOrder order = Mockito.inOrder(cache, events);
        order.verify(cache).evict("f1");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EntityChangedEvent>> published = ArgumentCaptor.forClass(List.class);
        order.verify(events).publishAll(published.capture());
        assertThat(published.getValue()).extracting(EntityChangedEvent::entityType).containsExactly("Branch", "Product");
    }

    @Test
    void restoreIsConflictWhenFranchiseIsDeleted() {
        when(franchiseService.findIncludingDeleted("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null).deletedAt(EARLIER)));
        when(branches.findByIdAndFranchiseId("b1", "f1")).thenReturn(Mono.empty());

        StepVerifier.create(service.restore("f1", "b1")).expectError(ConflictException.class).verify();
    }

    @Test
    void restoreOfActiveBranchIsConflict() {
        when(branches.findByIdAndFranchiseId("b1", "f1")).thenReturn(Mono.just(branch("b1", "f1", "Centro")));

        StepVerifier.create(service.restore("f1", "b1")).expectError(ConflictException.class).verify();
    }

    @Test
    void restoreBringsBackProductsDeletedWithTheBranch() {
        when(branches.findByIdAndFranchiseId("b1", "f1")).thenReturn(Mono.just(branch("b1", "f1", "Centro").deletedAt(EARLIER)));
        when(products.findByBranchIdAndDeletedAt("b1", EARLIER))
                .thenReturn(Flux.just(product("p1", "b1", "Burger", 3).deletedAt(EARLIER)));

        StepVerifier.create(service.restore("f1", "b1"))
                .assertNext(branch -> assertThat(branch.deletedAt()).isNull())
                .verifyComplete();

        ArgumentCaptor<Product> product = ArgumentCaptor.forClass(Product.class);
        verify(products).save(product.capture());
        assertThat(product.getValue().deletedAt()).isNull();
    }
}
