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
import com.evalart.franchises.domain.exception.DuplicateNameException;
import com.evalart.franchises.domain.exception.InsufficientStockException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.domain.exception.StockConflictException;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.domain.repository.ProductStockStore;
import com.evalart.franchises.i18n.TranslatedName;
import java.util.Map;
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
class ProductServiceTest {

    @Mock BranchService branchService;
    @Mock FranchiseService franchiseService;
    @Mock ProductRepository products;
    @Mock ProductStockStore stockStore;
    @Mock AuditLogService audit;
    @Mock FranchiseCache cache;
    @Mock ChangeEventPublisher events;

    ProductService service;

    @BeforeEach
    void setUp() {
        service = new ProductService(branchService, franchiseService, products, stockStore, audit, cache, events, CLOCK);
        when(events.publish(any())).thenReturn(Mono.empty());
        when(events.publishAll(any())).thenReturn(Mono.empty());
        when(cache.evict(any())).thenReturn(Mono.empty());
        when(cache.topStock(anyString(), any())).thenAnswer(call -> call.getArgument(1));
        when(branchService.findActiveById("f1", "b1")).thenReturn(Mono.just(branch("b1", "f1", "Centro")));
        when(products.save(any(Product.class))).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(audit.record(any(), anyString(), any(), any(), any())).thenReturn(Mono.empty());
        when(products.existsByBranchIdAndEsNameIgnoreCaseAndDeletedAtIsNull(anyString(), anyString())).thenReturn(Mono.just(false));
        when(products.existsByBranchIdAndEnNameIgnoreCaseAndDeletedAtIsNull(anyString(), anyString())).thenReturn(Mono.just(false));
    }

    @Test
    void createsProductWithStock() {
        StepVerifier.create(service.create("f1", "b1", TranslatedName.of("Hamburguesa Clásica", "Classic Burger"), 25))
                .assertNext(product -> {
                    assertThat(product.stock()).isEqualTo(25);
                    assertThat(product.branchId()).isEqualTo("b1");
                    assertThat(product.franchiseId()).isEqualTo("f1");
                    assertThat(product.createdAt()).isEqualTo(NOW);
                })
                .verifyComplete();
        verify(audit).record(eq(AuditAction.CREATE), eq("Product"), any(), eq("Hamburguesa Clásica"), any());
    }

    @Test
    void createRejectsDuplicateEnglishNameInBranch() {
        when(products.existsByBranchIdAndEnNameIgnoreCaseAndDeletedAtIsNull("b1", "Classic Burger")).thenReturn(Mono.just(true));

        StepVerifier.create(service.create("f1", "b1", TranslatedName.of("Otra", "Classic Burger"), 1))
                .expectError(DuplicateNameException.class)
                .verify();
    }

    @Test
    void updateStockRecordsPreviousAndNewValue() {
        when(products.findByIdAndBranchIdAndDeletedAtIsNull("p1", "b1")).thenReturn(Mono.just(product("p1", "b1", "Burger", 5)));
        when(stockStore.setStock("f1", "b1", "p1", 40, null, NOW)).thenReturn(Mono.just(product("p1", "b1", "Burger", 40)));

        StepVerifier.create(service.updateStock("f1", "b1", "p1", 40, null))
                .assertNext(product -> assertThat(product.stock()).isEqualTo(40))
                .verifyComplete();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> changes = ArgumentCaptor.forClass(Map.class);
        verify(audit).record(eq(AuditAction.UPDATE), eq("Product"), any(), any(), changes.capture());
        assertThat(changes.getValue()).containsEntry("stock", Map.of("from", 5, "to", 40));
        verify(cache).evict("f1");
    }

    @Test
    void productFromAnotherBranchIsNotFound() {
        when(products.findByIdAndBranchIdAndDeletedAtIsNull("p1", "b1")).thenReturn(Mono.empty());

        StepVerifier.create(service.updateStock("f1", "b1", "p1", 1, null)).expectError(ResourceNotFoundException.class).verify();
    }

    @Test
    void deleteSoftDeletesWithClockTimestamp() {
        when(products.findByIdAndBranchIdAndDeletedAtIsNull("p1", "b1")).thenReturn(Mono.just(product("p1", "b1", "Burger", 5)));

        StepVerifier.create(service.delete("f1", "b1", "p1")).verifyComplete();

        ArgumentCaptor<Product> saved = ArgumentCaptor.forClass(Product.class);
        verify(products).save(saved.capture());
        assertThat(saved.getValue().deletedAt()).isEqualTo(NOW);
        verify(cache).evict("f1");
    }

    @Test
    void topStockPicksHighestStockPerBranchWithNameTieBreak() {
        var centro = branch("b1", "f1", "Centro");
        var norte = branch("b2", "f1", "Norte");
        var vacia = branch("b3", "f1", "Vacia");
        when(franchiseService.findActiveById("f1")).thenReturn(Mono.just(franchise("f1", "Corral", null)));
        when(branchService.findAll("f1")).thenReturn(Flux.just(centro, norte, vacia));
        when(products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc("b1")).thenReturn(Flux.just(
                product("p1", "b1", "Beta", 10), product("p2", "b1", "Alfa", 10), product("p3", "b1", "Gamma", 3)));
        when(products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc("b2")).thenReturn(Flux.just(product("p4", "b2", "Solo", 1)));
        when(products.findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc("b3")).thenReturn(Flux.empty());

        StepVerifier.create(service.findTopStockPerBranch("f1"))
                .assertNext(top -> {
                    assertThat(top.branch().id()).isEqualTo("b1");
                    assertThat(top.product().esName()).isEqualTo("Alfa");
                })
                .assertNext(top -> assertThat(top.product().id()).isEqualTo("p4"))
                .verifyComplete();
    }

    @Test
    void movementAppliesDeltaAndAuditsPreviousStock() {
        when(stockStore.applyDelta("f1", "b1", "p1", -20, NOW)).thenReturn(Mono.just(product("p1", "b1", "Burger", 80)));

        StepVerifier.create(service.moveStock("f1", "b1", "p1", -20))
                .assertNext(product -> assertThat(product.stock()).isEqualTo(80))
                .verifyComplete();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> changes = ArgumentCaptor.forClass(Map.class);
        verify(audit).record(eq(AuditAction.UPDATE), eq("Product"), any(), any(), changes.capture());
        assertThat(changes.getValue()).containsEntry("stock", Map.of("from", 100, "to", 80));
        verify(cache).evict("f1");
    }

    @Test
    void rejectedMovementReportsAvailableStockAndIsAudited() {
        when(stockStore.applyDelta("f1", "b1", "p1", -20, NOW)).thenReturn(Mono.empty());
        when(products.findByIdAndBranchId("p1", "b1")).thenReturn(Mono.just(product("p1", "b1", "Burger", 15)));

        StepVerifier.create(service.moveStock("f1", "b1", "p1", -20))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(InsufficientStockException.class);
                    assertThat(((InsufficientStockException) error).available()).isEqualTo(15);
                    assertThat(((InsufficientStockException) error).requested()).isEqualTo(20);
                })
                .verify();

        verify(audit).record(eq(AuditAction.STOCK_REJECTED), eq("Product"), any(), any(), any());
        verify(cache, never()).evict(anyString());
        verify(events, never()).publish(any());
    }

    @Test
    void movementOnMissingProductIsNotFound() {
        when(stockStore.applyDelta("f1", "b1", "p1", -1, NOW)).thenReturn(Mono.empty());
        when(products.findByIdAndBranchId("p1", "b1")).thenReturn(Mono.empty());

        StepVerifier.create(service.moveStock("f1", "b1", "p1", -1)).expectError(ResourceNotFoundException.class).verify();
    }

    @Test
    void versionMismatchOnAbsoluteSetReportsCurrentStock() {
        when(products.findByIdAndBranchIdAndDeletedAtIsNull("p1", "b1")).thenReturn(Mono.just(product("p1", "b1", "Burger", 5)));
        when(stockStore.setStock("f1", "b1", "p1", 9, 7L, NOW)).thenReturn(Mono.empty());
        when(products.findByIdAndBranchId("p1", "b1")).thenReturn(Mono.just(product("p1", "b1", "Burger", 5)));

        StepVerifier.create(service.updateStock("f1", "b1", "p1", 9, 7L))
                .expectError(StockConflictException.class)
                .verify();
    }

    @Test
    void stockMovementPublishesTheNewStockOnlyAfterTheCacheWasEvicted() {
        when(stockStore.applyDelta("f1", "b1", "p1", -20, NOW)).thenReturn(Mono.just(product("p1", "b1", "Burger", 80)));

        StepVerifier.create(service.moveStock("f1", "b1", "p1", -20)).expectNextCount(1).verifyComplete();

        InOrder order = Mockito.inOrder(cache, events);
        order.verify(cache).evict("f1");
        ArgumentCaptor<EntityChangedEvent> event = ArgumentCaptor.forClass(EntityChangedEvent.class);
        order.verify(events).publish(event.capture());
        assertThat(event.getValue().action()).isEqualTo(AuditAction.UPDATE);
        assertThat(event.getValue().entityType()).isEqualTo("Product");
        assertThat(event.getValue().entityId()).isEqualTo("p1");
        assertThat(event.getValue().franchiseId()).isEqualTo("f1");
        assertThat(event.getValue().branchId()).isEqualTo("b1");
        assertThat(event.getValue().stock()).isEqualTo(80);
        assertThat(event.getValue().occurredAt()).isEqualTo(NOW);
    }

    @Test
    void createDeleteAndRestorePublishTheirActions() {
        when(products.findByIdAndBranchIdAndDeletedAtIsNull("p1", "b1")).thenReturn(Mono.just(product("p1", "b1", "Burger", 5)));
        when(branchService.findIncludingDeleted("f1", "b1")).thenReturn(Mono.just(branch("b1", "f1", "Centro")));
        when(products.findByIdAndBranchId("p1", "b1")).thenReturn(Mono.just(product("p1", "b1", "Burger", 5).deletedAt(EARLIER)));

        StepVerifier.create(service.create("f1", "b1", TranslatedName.of("Nueva", null), 1)).expectNextCount(1).verifyComplete();
        StepVerifier.create(service.delete("f1", "b1", "p1")).verifyComplete();
        StepVerifier.create(service.restore("f1", "b1", "p1")).expectNextCount(1).verifyComplete();

        ArgumentCaptor<EntityChangedEvent> event = ArgumentCaptor.forClass(EntityChangedEvent.class);
        verify(events, Mockito.times(3)).publish(event.capture());
        assertThat(event.getAllValues()).extracting(EntityChangedEvent::action)
                .containsExactly(AuditAction.CREATE, AuditAction.DELETE, AuditAction.RESTORE);
    }
}
