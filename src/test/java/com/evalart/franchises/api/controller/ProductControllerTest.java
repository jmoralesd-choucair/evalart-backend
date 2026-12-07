package com.evalart.franchises.api.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.i18n.TranslatedName;
import com.evalart.franchises.service.ProductService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@WebFluxTest(ProductController.class)
@Import(MessageSourceAutoConfiguration.class)
class ProductControllerTest {

    private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");
    private static final String ES = "/api/v1/es/franquicias/f1/sucursales/b1/productos";
    private static final String EN = "/api/v1/en/franchises/f1/branches/b1/products";

    @Autowired WebTestClient client;
    @MockitoBean ProductService productService;

    private static Product product(int stock) {
        return new Product("p1", "f1", "b1", "Hamburguesa Clásica", "Classic Burger", stock, NOW, NOW, null);
    }

    @Test
    void createDefaultsStockToZero() {
        when(productService.create("f1", "b1", TranslatedName.of("Hamburguesa Clásica", null), 0)).thenReturn(Mono.just(product(0)));

        client.post().uri(ES).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Hamburguesa Clásica\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().valueMatches("Location", ".*" + ES + "/p1")
                .expectBody().jsonPath("$.stock").isEqualTo(0);
    }

    @Test
    void negativeStockOnCreateIsRejected() {
        client.post().uri(EN).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"X\",\"stock\":-1}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors.stock").isEqualTo("Stock must be between 0 and 1000000");
    }

    @Test
    void stockUpdateOnBothRouteSets() {
        when(productService.updateStock("f1", "b1", "p1", 40)).thenReturn(Mono.just(product(40)));

        client.patch().uri(ES + "/p1/stock").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"stock\":40}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.stock").isEqualTo(40);
        client.patch().uri(EN + "/p1/stock").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"stock\":40}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.name").isEqualTo("Classic Burger");
        verify(productService, org.mockito.Mockito.times(2)).updateStock("f1", "b1", "p1", 40);
    }

    @Test
    void missingStockIsRejectedInSpanish() {
        client.patch().uri(ES + "/p1/stock").contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors.stock").isEqualTo("El stock es obligatorio");
    }
}
