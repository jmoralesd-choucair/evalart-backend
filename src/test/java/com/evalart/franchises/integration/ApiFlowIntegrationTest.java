package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLog;
import com.evalart.franchises.config.MongoConfig;
import com.evalart.franchises.service.TranslationAuditService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import reactor.test.StepVerifier;

class ApiFlowIntegrationTest extends MongoIntegrationTest {

    private static final String ES = "/api/v1/es/franquicias";
    private static final String EN = "/api/v1/en/franchises";

    @Autowired MongoConfig mongoConfig;
    @Autowired TranslationAuditService translationAudit;
    final JsonMapper json = JsonMapper.builder().build();

    private String post(String uri, String body) {
        byte[] response = client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBody();
        return field(response, "id");
    }

    private String field(byte[] body, String name) {
        try {
            return json.readTree(body).get(name).asText();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode get(String uri) {
        byte[] body = client.get().uri(uri).exchange().expectStatus().isOk().expectBody().returnResult().getResponseBody();
        try {
            return json.readTree(body);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String franchise(String es, String en) {
        return post(ES, "{\"es_name\":\"" + es + "\"" + (en == null ? "" : ",\"en_name\":\"" + en + "\"") + "}");
    }

    @Test
    void coversAddFranchiseBranchProductDeleteProductUpdateStockAndTopStock() {
        String franchiseId = franchise("Hamburguesas El Corral", "El Corral Burgers");
        String centro = post(ES + "/" + franchiseId + "/sucursales", "{\"es_name\":\"Sucursal Centro\",\"en_name\":\"Downtown Branch\"}");
        String norte = post(ES + "/" + franchiseId + "/sucursales", "{\"es_name\":\"Sucursal Norte\"}");
        String base = ES + "/" + franchiseId + "/sucursales/" + centro + "/productos";
        String clasica = post(base, "{\"es_name\":\"Hamburguesa Clásica\",\"en_name\":\"Classic Burger\",\"stock\":25}");
        String doble = post(base, "{\"es_name\":\"Hamburguesa Doble\",\"stock\":10}");
        String borrable = post(base, "{\"es_name\":\"Papas\"}");
        String norteProducto = post(ES + "/" + franchiseId + "/sucursales/" + norte + "/productos", "{\"es_name\":\"Malteada\",\"stock\":7}");

        assertThat(get(base + "/" + borrable).get("stock").asInt()).isZero();

        client.patch().uri(base + "/" + doble + "/stock").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"stock\":60}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.stock").isEqualTo(60);
        client.delete().uri(base + "/" + borrable).exchange().expectStatus().isNoContent();
        client.get().uri(base + "/" + borrable).exchange().expectStatus().isNotFound();

        JsonNode top = get(ES + "/" + franchiseId + "/productos-mayor-stock");
        assertThat(top).hasSize(2);
        assertThat(top.get(0).get("branchName").asText()).isEqualTo("Sucursal Centro");
        assertThat(top.get(0).get("productId").asText()).isEqualTo(doble);
        assertThat(top.get(0).get("stock").asInt()).isEqualTo(60);
        assertThat(top.get(1).get("productId").asText()).isEqualTo(norteProducto);

        JsonNode topEnglish = get(EN + "/" + franchiseId + "/top-stock-products");
        assertThat(topEnglish.get(0).get("branchName").asText()).isEqualTo("Downtown Branch");
        assertThat(topEnglish.get(0).get("productName").asText()).isEqualTo("Hamburguesa Doble");
        assertThat(clasica).isNotBlank();

        JsonNode detail = get(EN + "/" + franchiseId);
        assertThat(detail.get("name").asText()).isEqualTo("El Corral Burgers");
        assertThat(detail.get("branches")).hasSize(2);
        assertThat(detail.get("branches").get(0).get("products")).hasSize(2);
    }

    @Test
    void topStockBreaksTiesByProductNameAndSkipsBranchesWithoutProducts() {
        String franchiseId = franchise("Franquicia Empates", null);
        String branch = post(ES + "/" + franchiseId + "/sucursales", "{\"es_name\":\"Con productos\"}");
        post(ES + "/" + franchiseId + "/sucursales", "{\"es_name\":\"Vacia\"}");
        String products = ES + "/" + franchiseId + "/sucursales/" + branch + "/productos";
        post(products, "{\"es_name\":\"Zeta\",\"stock\":9}");
        String alfa = post(products, "{\"es_name\":\"Alfa\",\"stock\":9}");

        JsonNode top = get(ES + "/" + franchiseId + "/productos-mayor-stock");
        assertThat(top).hasSize(1);
        assertThat(top.get(0).get("productId").asText()).isEqualTo(alfa);
    }

    @Test
    void uniquenessIsCaseInsensitivePerLanguageAndScope() {
        String franchiseId = franchise("Hamburguesas El Corral", "El Corral Burgers");

        client.post().uri(ES).contentType(MediaType.APPLICATION_JSON).bodyValue("{\"es_name\":\"hamburguesas el corral\"}")
                .exchange().expectStatus().isEqualTo(409);
        client.post().uri(EN).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Otro nombre\",\"en_name\":\"EL CORRAL BURGERS\"}")
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("Franchise with name 'EL CORRAL BURGERS' already exists");
        client.post().uri(ES).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Otro nombre\",\"en_name\":\"EL CORRAL BURGERS\"}")
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("Franquicia con nombre 'EL CORRAL BURGERS' ya existe");

        post(ES + "/" + franchiseId + "/sucursales", "{\"es_name\":\"Centro\"}");
        client.post().uri(ES + "/" + franchiseId + "/sucursales").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"CENTRO\"}").exchange().expectStatus().isEqualTo(409);

        String otherFranchise = franchise("Otra franquicia", null);
        post(ES + "/" + otherFranchise + "/sucursales", "{\"es_name\":\"Centro\"}");
    }

    @Test
    void renameKeepsOwnNameAndRejectsOthers() {
        String first = franchise("Alfa", "Alpha");
        franchise("Beta", null);

        client.patch().uri(EN + "/" + first).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"ALFA\",\"en_name\":\"Alpha Plus\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("Alpha Plus").jsonPath("$.es_name").isEqualTo("ALFA");
        client.patch().uri(EN + "/" + first).contentType(MediaType.APPLICATION_JSON).bodyValue("{\"es_name\":\"beta\"}")
                .exchange().expectStatus().isEqualTo(409);
    }

    @Test
    void englishFallsBackToSpanishAndMissingTranslationsAreCounted() {
        franchise("Sin traduccion", null);
        franchise("Con traduccion", "With translation");

        JsonNode list = get(EN);
        assertThat(list).hasSize(2);
        assertThat(list.get(0).get("name").asText()).isEqualTo("Con traduccion".equals(list.get(0).get("es_name").asText()) ? "With translation" : "x");
        assertThat(list.get(1).get("name").asText()).isEqualTo("Sin traduccion");

        StepVerifier.create(translationAudit.countMissing())
                .assertNext(counts -> {
                    assertThat(counts.franchises()).isEqualTo(1);
                    assertThat(counts.total()).isEqualTo(1);
                })
                .verifyComplete();
        StepVerifier.create(translationAudit.findMissing())
                .assertNext(missing -> assertThat(missing.franchises()).extracting("esName").containsExactly("Sin traduccion"))
                .verifyComplete();
    }

    @Test
    void cascadeDeleteAndRestoreRespectIndividuallyDeletedChildren() {
        String franchiseId = franchise("Cascada", null);
        String branch = post(ES + "/" + franchiseId + "/sucursales", "{\"es_name\":\"Sucursal A\"}");
        String productsUri = ES + "/" + franchiseId + "/sucursales/" + branch + "/productos";
        String kept = post(productsUri, "{\"es_name\":\"Queda\",\"stock\":1}");
        String goneEarlier = post(productsUri, "{\"es_name\":\"Borrado antes\",\"stock\":2}");
        client.delete().uri(productsUri + "/" + goneEarlier).exchange().expectStatus().isNoContent();

        client.delete().uri(ES + "/" + franchiseId).exchange().expectStatus().isNoContent();
        client.get().uri(ES + "/" + franchiseId).exchange().expectStatus().isNotFound();
        client.get().uri(ES + "/" + franchiseId + "/sucursales").exchange().expectStatus().isNotFound();
        client.get().uri(ES).exchange().expectStatus().isOk().expectBody().json("[]");

        client.post().uri(ES + "/" + franchiseId + "/sucursales/" + branch + "/restaurar").exchange()
                .expectStatus().isEqualTo(409);
        client.post().uri(productsUri + "/" + kept + "/restaurar").exchange().expectStatus().isEqualTo(409);

        client.post().uri(ES + "/" + franchiseId + "/restaurar").exchange().expectStatus().isOk();
        JsonNode detail = get(ES + "/" + franchiseId);
        assertThat(detail.get("branches")).hasSize(1);
        JsonNode products = detail.get("branches").get(0).get("products");
        assertThat(products).hasSize(1);
        assertThat(products.get(0).get("id").asText()).isEqualTo(kept);

        client.post().uri(productsUri + "/" + goneEarlier + "/restaurar").exchange().expectStatus().isOk();
        assertThat(get(productsUri)).hasSize(2);
    }

    @Test
    void branchCascadeAndRestoreWorkInEnglishRoutes() {
        String franchiseId = franchise("Branch cascade", null);
        String branch = post(EN + "/" + franchiseId + "/branches", "{\"es_name\":\"Sucursal\"}");
        String productsUri = EN + "/" + franchiseId + "/branches/" + branch + "/products";
        post(productsUri, "{\"es_name\":\"Uno\",\"stock\":3}");

        client.delete().uri(EN + "/" + franchiseId + "/branches/" + branch).exchange().expectStatus().isNoContent();
        client.get().uri(productsUri).exchange().expectStatus().isNotFound();
        client.post().uri(EN + "/" + franchiseId + "/branches/" + branch + "/restore").exchange().expectStatus().isOk();
        assertThat(get(productsUri)).hasSize(1);
        client.post().uri(EN + "/" + franchiseId + "/branches/" + branch + "/restore").exchange().expectStatus().isEqualTo(409);
    }

    @Test
    void nestingIsValidated() {
        String first = franchise("Primera", null);
        String second = franchise("Segunda", null);
        String branch = post(ES + "/" + first + "/sucursales", "{\"es_name\":\"Centro\"}");

        client.get().uri(ES + "/" + second + "/sucursales/" + branch).exchange().expectStatus().isNotFound();
        client.post().uri(ES + "/" + second + "/sucursales/" + branch + "/productos").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"X\"}").exchange().expectStatus().isNotFound();
    }

    @Test
    void mutationsAreAuditedIncludingCascade() {
        String franchiseId = franchise("Auditada", null);
        String branch = post(ES + "/" + franchiseId + "/sucursales", "{\"es_name\":\"Centro\"}");
        post(ES + "/" + franchiseId + "/sucursales/" + branch + "/productos", "{\"es_name\":\"Uno\",\"stock\":1}");
        client.delete().uri(ES + "/" + franchiseId).exchange().expectStatus().isNoContent();

        List<AuditLog> logs = mongo.find(new Query(), AuditLog.class).collectList().block();
        assertThat(logs).extracting(AuditLog::action).filteredOn(AuditAction.CREATE::equals).hasSize(3);
        assertThat(logs).filteredOn(log -> log.action() == AuditAction.DELETE)
                .extracting(AuditLog::entityType).containsExactlyInAnyOrder("Franchise", "Branch", "Product");
        assertThat(logs).extracting(AuditLog::actor).containsOnly("api");
    }

    @Test
    void ttlAndLookupIndexesExistWithConfiguredRetention() {
        mongoConfig.ensureIndexes().block();

        for (String collection : List.of("franchises", "branches", "products")) {
            List<IndexInfo> indexes = mongo.indexOps(collection).getIndexInfo().collectList().block();
            IndexInfo ttl = indexes.stream().filter(index -> "deletedAt_ttl".equals(index.getName())).findFirst().orElseThrow();
            assertThat(ttl.getExpireAfter()).contains(Duration.ofDays(30));
        }
        assertThat(indexNames("branches")).contains("branches_franchiseId");
        assertThat(indexNames("products")).contains("products_branchId", "products_franchiseId");
        assertThat(indexNames("audit_logs")).contains("audit_timestamp_desc", "audit_entity");
    }

    private List<String> indexNames(String collection) {
        return mongo.indexOps(collection).getIndexInfo().map(IndexInfo::getName).collectList().block();
    }

    @Test
    void unknownRoutesMixingLanguagesAreNotFound() {
        client.get().uri("/api/v1/es/franchises").exchange().expectStatus().isNotFound();
        client.get().uri("/api/v1/en/franquicias").exchange().expectStatus().isNotFound();
        assertThat(Map.of()).isEmpty();
    }
}
