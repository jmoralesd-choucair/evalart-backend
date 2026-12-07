package com.evalart.franchises.service;

import static com.evalart.franchises.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.FranchiseRepository;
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
class FranchiseServiceTest {

    @Mock FranchiseRepository franchises;
    @Mock BranchRepository branches;
    @Mock ProductRepository products;
    @Mock AuditLogService audit;
    @Mock FranchiseCache cache;
    @Mock ChangeEventPublisher events;

    FranchiseService service;

    @BeforeEach
    void setUp() {
        service = new FranchiseService(franchises, branches, products, audit, cache, events, CLOCK);
        when(events.publish(any())).thenReturn(Mono.empty());
        when(events.publishAll(any())).thenReturn(Mono.empty());
        when(cache.evict(any())).thenReturn(Mono.empty());
        when(cache.detail(anyString(), any())).thenAnswer(call -> call.getArgument(1));
        when(franchises.save(any(Franchise.class))).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(branches.save(any(Branch.class))).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(products.save(any(Product.class))).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(audit.record(any(), anyString(), any(), any(), any())).thenReturn(Mono.empty());
        when(franchises.existsByEsNameIgnoreCaseAndDeletedAtIsNull(anyString())).thenReturn(Mono.just(false));
        when(franchises.existsByEnNameIgnoreCaseAndDeletedAtIsNull(anyString())).thenReturn(Mono.just(false));
    }

    @Test
    void createsFranchiseWithClockTimestampAndAudit() {
        StepVerifier.create(service.create(TranslatedName.of(" Hamburguesas El Corral ", "El Corral Burgers")))
                .assertNext(created -> {
                    assertThat(created.esName()).isEqualTo("Hamburguesas El Corral");
                    assertThat(created.enName()).isEqualTo("El Corral Burgers");
                    assertThat(created.createdAt()).isEqualTo(NOW);
                    assertThat(created.deletedAt()).isNull();
                })
                .verifyComplete();

        verify(audit).record(eq(AuditAction.CREATE), eq("Franchise"), any(), eq("Hamburguesas El Corral"), any());
    }

    @Test
    void rejectsDuplicateSpanishName() {
        when(franchises.existsByEsNameIgnoreCaseAndDeletedAtIsNull("Hamburguesas El Corral")).thenReturn(Mono.just(true));

        StepVerifier.create(service.create(TranslatedName.of("Hamburguesas El Corral", null)))
                .expectError(DuplicateNameException.class)
                .verify();

        verify(franchises, never()).save(any());
    }

    @Test
    void rejectsDuplicateEnglishNameOnlyWhenProvided() {
        when(franchises.existsByEnNameIgnoreCaseAndDeletedAtIsNull("El Corral Burgers")).thenReturn(Mono.just(true));

        StepVerifier.create(service.create(TranslatedName.of("Otra", "El Corral Burgers")))
                .expectError(DuplicateNameException.class)
                .verify();

        StepVerifier.create(service.create(TranslatedName.of("Otra", null))).expectNextCount(1).verifyComplete();
        verify(franchises, never()).existsByEnNameIgnoreCaseAndDeletedAtIsNull(null);
    }

    @Test
    void renameIgnoresUniquenessAgainstItself() {
        when(franchises.findByIdAndDeletedAtIsNull("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null)));
        when(franchises.existsByEsNameIgnoreCaseAndDeletedAtIsNull("CORRAL")).thenReturn(Mono.just(true));

        StepVerifier.create(service.rename("f1", TranslatedName.of("CORRAL", "Corral EN")))
                .assertNext(renamed -> {
                    assertThat(renamed.esName()).isEqualTo("CORRAL");
                    assertThat(renamed.enName()).isEqualTo("Corral EN");
                    assertThat(renamed.updatedAt()).isEqualTo(NOW);
                })
                .verifyComplete();
    }

    @Test
    void renameOfMissingFranchiseFails() {
        when(franchises.findByIdAndDeletedAtIsNull("nope")).thenReturn(Mono.empty());

        StepVerifier.create(service.rename("nope", TranslatedName.of("X", null)))
                .expectError(ResourceNotFoundException.class)
                .verify();
    }

    @Test
    void deleteCascadesWithSameTimestamp() {
        when(franchises.findByIdAndDeletedAtIsNull("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null)));
        when(branches.findByFranchiseIdAndDeletedAtIsNullOrderByEsNameAsc("f1"))
                .thenReturn(Flux.just(branch("b1", "f1", "Centro")));
        when(products.findByFranchiseIdAndDeletedAtIsNull("f1")).thenReturn(Flux.just(product("p1", "b1", "Burger", 5)));

        StepVerifier.create(service.delete("f1")).verifyComplete();

        ArgumentCaptor<Franchise> franchise = ArgumentCaptor.forClass(Franchise.class);
        ArgumentCaptor<Branch> branch = ArgumentCaptor.forClass(Branch.class);
        ArgumentCaptor<Product> product = ArgumentCaptor.forClass(Product.class);
        verify(franchises).save(franchise.capture());
        verify(branches).save(branch.capture());
        verify(products).save(product.capture());
        assertThat(franchise.getValue().deletedAt()).isEqualTo(NOW);
        assertThat(branch.getValue().deletedAt()).isEqualTo(NOW);
        assertThat(product.getValue().deletedAt()).isEqualTo(NOW);
        verify(audit).record(eq(AuditAction.DELETE), eq("Franchise"), any(), any(), any());
        verify(audit).record(eq(AuditAction.DELETE), eq("Branch"), any(), any(), any());
        verify(audit).record(eq(AuditAction.DELETE), eq("Product"), any(), any(), any());
        InOrder order = Mockito.inOrder(cache, events);
        order.verify(cache).evict("f1");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EntityChangedEvent>> published = ArgumentCaptor.forClass(List.class);
        order.verify(events).publishAll(published.capture());
        assertThat(published.getValue()).extracting(EntityChangedEvent::entityType)
                .containsExactly("Franchise", "Branch", "Product");
        assertThat(published.getValue()).extracting(EntityChangedEvent::action).containsOnly(AuditAction.DELETE);
    }

    @Test
    void restoreBringsBackOnlyChildrenDeletedWithIt() {
        Franchise deleted = franchise("f1", "Corral", null).deletedAt(EARLIER);
        when(franchises.findById("f1")).thenReturn(Mono.just(deleted));
        when(branches.findByFranchiseIdAndDeletedAt("f1", EARLIER))
                .thenReturn(Flux.just(branch("b1", "f1", "Centro").deletedAt(EARLIER)));
        when(products.findByFranchiseIdAndDeletedAt("f1", EARLIER)).thenReturn(Flux.empty());

        StepVerifier.create(service.restore("f1"))
                .assertNext(restored -> assertThat(restored.deletedAt()).isNull())
                .verifyComplete();

        ArgumentCaptor<Branch> branch = ArgumentCaptor.forClass(Branch.class);
        verify(branches).save(branch.capture());
        assertThat(branch.getValue().deletedAt()).isNull();
        verify(audit).record(eq(AuditAction.RESTORE), eq("Franchise"), any(), any(), any());
        verify(audit).record(eq(AuditAction.RESTORE), eq("Branch"), any(), any(), any());
        InOrder order = Mockito.inOrder(cache, events);
        order.verify(cache).evict("f1");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EntityChangedEvent>> published = ArgumentCaptor.forClass(List.class);
        order.verify(events).publishAll(published.capture());
        assertThat(published.getValue()).extracting(EntityChangedEvent::entityType).containsExactly("Franchise", "Branch");
    }

    @Test
    void restoreFailsWhenNameIsTakenByActiveFranchise() {
        when(franchises.findById("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null).deletedAt(EARLIER)));
        when(franchises.existsByEsNameIgnoreCaseAndDeletedAtIsNull("Corral")).thenReturn(Mono.just(true));

        StepVerifier.create(service.restore("f1")).expectError(DuplicateNameException.class).verify();
    }

    @Test
    void restoreOfActiveFranchiseIsConflict() {
        when(franchises.findById("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null)));

        StepVerifier.create(service.restore("f1")).expectError(ConflictException.class).verify();
    }

    @Test
    void findDetailGroupsProductsUnderTheirBranch() {
        when(franchises.findByIdAndDeletedAtIsNull("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null)));
        when(branches.findByFranchiseIdAndDeletedAtIsNullOrderByEsNameAsc("f1"))
                .thenReturn(Flux.just(branch("b1", "f1", "Centro"), branch("b2", "f1", "Norte")));
        when(products.findByFranchiseIdAndDeletedAtIsNull("f1"))
                .thenReturn(Flux.just(product("p2", "b1", "Zeta", 1), product("p1", "b1", "Alfa", 2)));

        StepVerifier.create(service.findDetail("f1"))
                .assertNext(detail -> {
                    assertThat(detail.branches()).hasSize(2);
                    assertThat(detail.branches().get(0).products()).extracting(Product::esName).containsExactly("Alfa", "Zeta");
                    assertThat(detail.branches().get(1).products()).isEmpty();
                })
                .verifyComplete();
    }
}
