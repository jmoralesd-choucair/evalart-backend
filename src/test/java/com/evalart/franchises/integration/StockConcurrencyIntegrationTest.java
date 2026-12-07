package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLog;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

class StockConcurrencyIntegrationTest extends MongoIntegrationTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private String productUri;

    @BeforeEach
    void createProductWithStock100() throws Exception {
        String franchise = idOf(client.post().uri("/api/v1/en/franchises").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Stock Franquicia\"}").exchange().expectBody().returnResult().getResponseBody());
        String branch = idOf(client.post().uri("/api/v1/en/franchises/" + franchise + "/branches").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Stock Sucursal\"}").exchange().expectBody().returnResult().getResponseBody());
        String product = idOf(client.post().uri("/api/v1/en/franchises/" + franchise + "/branches/" + branch + "/products")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"es_name\":\"Stock Producto\",\"stock\":100}")
                .exchange().expectBody().returnResult().getResponseBody());
        productUri = "/api/v1/en/franchises/" + franchise + "/branches/" + branch + "/products/" + product;
    }

    private String idOf(byte[] body) throws Exception {
        return json.readTree(body).get("id").asText();
    }

    private WebTestClient.ResponseSpec move(int delta) {
        return client.post().uri(productUri + "/stock/movements").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"delta\":" + delta + "}").exchange();
    }

    private int currentStock() throws Exception {
        byte[] body = client.get().uri(productUri).exchange().expectBody().returnResult().getResponseBody();
        return json.readTree(body).get("stock").asInt();
    }

    @Test
    void scenarioA_exactlyDrainingThenRejecting() throws Exception {
        move(-80).expectStatus().isOk().expectBody().jsonPath("$.stock").isEqualTo(20);
        move(-20).expectStatus().isOk().expectBody().jsonPath("$.stock").isEqualTo(0);
        move(-5).expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.available").isEqualTo(0)
                .jsonPath("$.requested").isEqualTo(5);
        assertThat(currentStock()).isZero();
    }

    @Test
    void scenarioB_secondMovementRejectedKeepsStockUntouched() throws Exception {
        move(-80).expectStatus().isOk();
        move(-5).expectStatus().isOk().expectBody().jsonPath("$.stock").isEqualTo(15);
        move(-20).expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.available").isEqualTo(15)
                .jsonPath("$.requested").isEqualTo(20)
                .jsonPath("$.detail").isEqualTo("Insufficient stock: only 15 units available, 20 requested.");
        assertThat(currentStock()).isEqualTo(15);

        List<AuditLog> rejected = mongo.find(new Query(), AuditLog.class).filter(log -> log.action() == AuditAction.STOCK_REJECTED)
                .collectList().block();
        assertThat(rejected).hasSize(1);
        assertThat(rejected.get(0).changes()).containsEntry("available", 15).containsEntry("requested", -20);
    }

    @Test
    void spanishRouteReportsInsufficientStockInSpanish() {
        String spanishUri = productUri.replace("/en/franchises", "/es/franquicias").replace("/branches/", "/sucursales/")
                .replace("/products/", "/productos/");
        client.post().uri(spanishUri + "/stock/movimientos").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"delta\":-80}")
                .exchange().expectStatus().isOk();
        client.post().uri(spanishUri + "/stock/movimientos").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"delta\":-50}")
                .exchange().expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.detail").isEqualTo("Stock insuficiente: solo quedan 20 unidades disponibles y se solicitaron 50.");
    }

    @Test
    void parallelMovementsNeverOversell() throws Exception {
        WebClient webClient = WebClient.create("http://localhost:" + port);

        List<Integer> statuses = Flux.range(0, 50)
                .flatMap(i -> webClient.post().uri(productUri + "/stock/movements")
                        .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"delta\":-3}")
                        .exchangeToMono(response -> response.releaseBody().thenReturn(response.statusCode().value())), 50)
                .collectList()
                .block();

        assertThat(statuses).hasSize(50);
        assertThat(statuses.stream().filter(status -> status == 200).count()).isEqualTo(33);
        assertThat(statuses.stream().filter(status -> status == 409).count()).isEqualTo(17);
        assertThat(currentStock()).isEqualTo(1);
    }

    @Test
    void ifMatchProtectsAbsoluteStockUpdates() throws Exception {
        var first = client.get().uri(productUri).exchange().expectStatus().isOk().expectHeader().exists("ETag")
                .returnResult(String.class);
        String etag = first.getResponseHeaders().getETag();
        JsonNode initial = json.readTree(first.getResponseBody().blockFirst());
        assertThat(etag).isEqualTo("\"" + initial.get("version").asLong() + "\"");

        move(-10).expectStatus().isOk();

        client.patch().uri(productUri + "/stock").header("If-Match", etag).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"stock\":500}")
                .exchange().expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.currentStock").isEqualTo(90)
                .jsonPath("$.currentVersion").isEqualTo(initial.get("version").asLong() + 1)
                .jsonPath("$.detail").isEqualTo("Stock was modified by another user; current value 90.");
        assertThat(currentStock()).isEqualTo(90);

        String freshEtag = "\"" + (initial.get("version").asLong() + 1) + "\"";
        var updated = client.patch().uri(productUri + "/stock").header("If-Match", freshEtag).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"stock\":500}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.stock").isEqualTo(500)
                .jsonPath("$.version").isEqualTo(initial.get("version").asLong() + 2)
                .returnResult();
        assertThat(updated.getResponseHeaders().getETag()).isEqualTo("\"" + (initial.get("version").asLong() + 2) + "\"");
    }

    @Test
    void movementBeyondMaximumIsRejected() {
        move(1_000_000).expectStatus().isEqualTo(409);
        move(-100).expectStatus().isOk();
    }
}
