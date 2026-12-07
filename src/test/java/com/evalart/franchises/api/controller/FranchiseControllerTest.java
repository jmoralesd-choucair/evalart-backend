package com.evalart.franchises.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.springframework.dao.OptimisticLockingFailureException;
import com.evalart.franchises.config.AdminProperties;
import com.evalart.franchises.domain.exception.DuplicateNameException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.i18n.TranslatedName;
import com.evalart.franchises.service.BranchWithProducts;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.FranchiseWithBranches;
import com.evalart.franchises.service.ProductService;
import com.evalart.franchises.service.TopStockProduct;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@WebFluxTest({FranchiseController.class})
@Import(MessageSourceAutoConfiguration.class)
@EnableConfigurationProperties(AdminProperties.class)
class FranchiseControllerTest {

    private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");

    @Autowired WebTestClient client;
    @MockitoBean FranchiseService franchiseService;
    @MockitoBean ProductService productService;

    private static Franchise franchise(String en) {
        return new Franchise("f1", "Hamburguesas El Corral", en, NOW, NOW, null);
    }

    @Test
    void spanishRouteCreatesFranchiseAndReturnsSpanishLocation() {
        when(franchiseService.create(any())).thenReturn(Mono.just(franchise("El Corral Burgers")));

        client.post().uri("/api/v1/es/franquicias").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Hamburguesas El Corral\",\"en_name\":\"El Corral Burgers\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().valueMatches("Location", ".*/api/v1/es/franquicias/f1")
                .expectBody()
                .jsonPath("$.name").isEqualTo("Hamburguesas El Corral")
                .jsonPath("$.es_name").isEqualTo("Hamburguesas El Corral")
                .jsonPath("$.en_name").isEqualTo("El Corral Burgers");

        verify(franchiseService).create(TranslatedName.of("Hamburguesas El Corral", "El Corral Burgers"));
    }

    @Test
    void englishRouteResolvesEnglishNameAndEnglishLocation() {
        when(franchiseService.create(any())).thenReturn(Mono.just(franchise("El Corral Burgers")));

        client.post().uri("/api/v1/en/franchises").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Hamburguesas El Corral\",\"en_name\":\"El Corral Burgers\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().valueMatches("Location", ".*/api/v1/en/franchises/f1")
                .expectBody().jsonPath("$.name").isEqualTo("El Corral Burgers");
    }

    @Test
    void englishRouteFallsBackToSpanishWhenNoEnglishName() {
        when(franchiseService.findAll()).thenReturn(Flux.just(franchise(null)));

        client.get().uri("/api/v1/en/franchises").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].name").isEqualTo("Hamburguesas El Corral")
                .jsonPath("$[0].en_name").isEmpty();
    }

    @Test
    void mixedLanguageRoutesAreNotExposed() {
        client.get().uri("/api/v1/es/franchises").exchange().expectStatus().isNotFound();
        client.get().uri("/api/v1/en/franquicias").exchange().expectStatus().isNotFound();
    }

    @Test
    void blankSpanishNameIsRejectedWithLocalizedProblemInSpanish() {
        client.post().uri("/api/v1/es/franquicias").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"  \"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.title").isEqualTo("Error de validación")
                .jsonPath("$.errors.es_name").isEqualTo("El nombre en español es obligatorio");
    }

    @Test
    void blankSpanishNameIsRejectedWithLocalizedProblemInEnglish() {
        client.post().uri("/api/v1/en/franchises").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"  \"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Validation failed")
                .jsonPath("$.errors.es_name").isEqualTo("The Spanish name is required");
    }

    @Test
    void tooLongEnglishNameIsRejected() {
        String longName = "x".repeat(101);

        client.post().uri("/api/v1/en/franchises").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Ok\",\"en_name\":\"" + longName + "\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors.en_name").isEqualTo("The name cannot exceed 100 characters");
    }

    @Test
    void malformedJsonIsBadRequestProblem() {
        client.post().uri("/api/v1/en/franchises").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{not json")
                .exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().jsonPath("$.title").isEqualTo("Malformed request");
    }

    @Test
    void duplicateNameIsConflictLocalizedPerRouteSet() {
        when(franchiseService.create(any())).thenReturn(Mono.error(new DuplicateNameException("Franchise", "Hamburguesas El Corral")));
        String body = "{\"es_name\":\"Hamburguesas El Corral\"}";

        client.post().uri("/api/v1/es/franquicias").contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("Franquicia con nombre 'Hamburguesas El Corral' ya existe");

        client.post().uri("/api/v1/en/franchises").contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("Franchise with name 'Hamburguesas El Corral' already exists");
    }

    @Test
    void missingFranchiseIsNotFoundLocalized() {
        when(franchiseService.findDetail("nope")).thenReturn(Mono.error(new ResourceNotFoundException("Franchise", "nope")));

        client.get().uri("/api/v1/es/franquicias/nope").exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Recurso no encontrado")
                .jsonPath("$.detail").isEqualTo("Franquicia con id 'nope' no existe");

        client.get().uri("/api/v1/en/franchises/nope").exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.detail").isEqualTo("Franchise with id 'nope' was not found");
    }

    @Test
    void unexpectedErrorsDoNotLeakDetails() {
        when(franchiseService.findAll()).thenReturn(Flux.error(new IllegalStateException("secret internals")));

        client.get().uri("/api/v1/en/franchises").exchange()
                .expectStatus().is5xxServerError()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Internal error")
                .jsonPath("$.detail").isEqualTo("An unexpected error occurred");
    }

    @Test
    void detailIncludesBranchesAndProducts() {
        Branch branch = new Branch("b1", "f1", "Sucursal Centro", "Downtown", NOW, NOW, null);
        Product product = new Product("p1", "f1", "b1", "Hamburguesa Clásica", null, 25, 0L, NOW, NOW, null);
        when(franchiseService.findDetail("f1")).thenReturn(Mono.just(
                new FranchiseWithBranches(franchise(null), List.of(new BranchWithProducts(branch, List.of(product))))));

        client.get().uri("/api/v1/en/franchises/f1").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.branches[0].name").isEqualTo("Downtown")
                .jsonPath("$.branches[0].products[0].name").isEqualTo("Hamburguesa Clásica")
                .jsonPath("$.branches[0].products[0].stock").isEqualTo(25);
    }

    @Test
    void deleteReturnsNoContent() {
        when(franchiseService.delete("f1")).thenReturn(Mono.empty());

        client.delete().uri("/api/v1/en/franchises/f1").exchange().expectStatus().isNoContent();
    }

    @Test
    void restoreRoutesExistInBothLanguages() {
        when(franchiseService.restore("f1")).thenReturn(Mono.just(franchise(null)));

        client.post().uri("/api/v1/es/franquicias/f1/restaurar").exchange().expectStatus().isOk();
        client.post().uri("/api/v1/en/franchises/f1/restore").exchange().expectStatus().isOk();
        client.post().uri("/api/v1/en/franchises/f1/restaurar").exchange().expectStatus().isNotFound();
    }

    @Test
    void topStockRoutesResolveNamesInRequestLanguage() {
        Branch branch = new Branch("b1", "f1", "Sucursal Centro", "Downtown", NOW, NOW, null);
        Product product = new Product("p1", "f1", "b1", "Hamburguesa Clásica", "Classic Burger", 25, 0L, NOW, NOW, null);
        when(productService.findTopStockPerBranch("f1")).thenReturn(Flux.just(new TopStockProduct(branch, product)));

        client.get().uri("/api/v1/en/franchises/f1/top-stock-products").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].branchName").isEqualTo("Downtown")
                .jsonPath("$[0].productName").isEqualTo("Classic Burger")
                .jsonPath("$[0].stock").isEqualTo(25);

        client.get().uri("/api/v1/es/franquicias/f1/productos-mayor-stock").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].branchName").isEqualTo("Sucursal Centro")
                .jsonPath("$[0].productName").isEqualTo("Hamburguesa Clásica");
    }

    @Test
    void concurrentModificationIsReportedAsLocalizedConflict() {
        when(franchiseService.rename(eq("f1"), any()))
                .thenReturn(Mono.error(new OptimisticLockingFailureException("version mismatch")));

        client.patch().uri("/api/v1/es/franquicias/f1").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Nuevo\"}")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.detail").isEqualTo("El recurso fue modificado por otro usuario; vuelve a consultarlo e inténtalo de nuevo.");

        client.patch().uri("/api/v1/en/franchises/f1").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Nuevo\"}")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.detail").isEqualTo("The resource was modified by another user; reload it and try again.");
    }
}
