package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;

import com.evalart.franchises.audit.AuditLog;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.i18n.TranslatedName;
import com.evalart.franchises.service.BranchService;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.ProductService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;

class AdminOpenAccessIntegrationTest extends MongoIntegrationTest {

    @Autowired ApplicationContext context;
    @Autowired FranchiseService franchises;
    @Autowired BranchService branches;
    @Autowired ProductService products;

    WebTestClient anonymous;
    WebTestClient anonymousWithCsrf;

    @BeforeEach
    void bindClients() {
        anonymous = WebTestClient.bindToApplicationContext(context).apply(springSecurity()).configureClient().build();
        anonymousWithCsrf = anonymous.mutateWith(csrf());
    }

    private static MultiValueMap<String, String> form(String... pairs) {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            form.add(pairs[i], pairs[i + 1]);
        }
        return form;
    }

    private List<AuditLog> auditLogs() {
        return mongo.findAll(AuditLog.class).collectList().block();
    }

    @Test
    void panelPagesAreServedWithoutCredentials() {
        franchises.create(TranslatedName.of("Hamburguesas El Corral", null)).block();

        for (String path : List.of("/admin", "/admin/franchises", "/admin/audit", "/admin/trash", "/admin/translations")) {
            anonymous.get().uri(path).exchange().expectStatus().isOk();
        }
    }

    @Test
    void headerShowsTheOpenAccessBadgeInsteadOfUserAndLogout() {
        String body = anonymous.get().uri("/admin").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
        String english = anonymous.get().uri("/admin?lang=en").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(body).contains("access-badge", "Acceso abierto").doesNotContain("/admin/logout", "class=\"whoami\"");
        assertThat(english).contains("Open access");
    }

    @Test
    void loginPageRedirectsToThePanel() {
        anonymous.get().uri("/admin/login").exchange().expectStatus().is3xxRedirection()
                .expectHeader().value(HttpHeaders.LOCATION, location -> assertThat(location).endsWith("/admin"));
    }

    @Test
    void anonymousPanelFormsCarryACsrfToken() {
        String form = anonymous.get().uri("/admin/franchises/new").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(form).contains("name=\"_csrf\"");
    }

    @Test
    void anonymousPanelPostWithCsrfModifiesDataAndIsAuditedAsPanel() {
        anonymousWithCsrf.post().uri("/admin/franchises").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form("esName", "Pollo Brasa", "enName", "Roast Chicken")))
                .exchange().expectStatus().is3xxRedirection();

        assertThat(mongo.findAll(Franchise.class).collectList().block()).singleElement()
                .satisfies(franchise -> assertThat(franchise.esName()).isEqualTo("Pollo Brasa"));
        assertThat(auditLogs()).singleElement().satisfies(log -> assertThat(log.actor()).isEqualTo("panel"));
    }

    @Test
    void anonymousStockMovementThroughThePanelIsAuditedAsPanel() {
        Franchise corral = franchises.create(TranslatedName.of("Hamburguesas El Corral", null)).block();
        var centro = branches.create(corral.id(), TranslatedName.of("Sucursal Centro", null)).block();
        Product clasica = products.create(corral.id(), centro.id(), TranslatedName.of("Hamburguesa Clásica", null), 10).block();
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), AuditLog.class).block();

        anonymousWithCsrf.post().uri("/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/products/" + clasica.id() + "/movements")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form("delta", "-4"))).exchange().expectStatus().is3xxRedirection();

        assertThat(mongo.findAll(Product.class).collectList().block()).singleElement()
                .satisfies(product -> assertThat(product.stock()).isEqualTo(6));
        assertThat(auditLogs()).singleElement().satisfies(log -> assertThat(log.actor()).isEqualTo("panel"));
    }

    @Test
    void anonymousPanelPostWithoutCsrfIsRejected() {
        anonymous.post().uri("/admin/franchises").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form("esName", "Sin token"))).exchange()
                .expectStatus().isForbidden();

        assertThat(mongo.findAll(Franchise.class).collectList().block()).isEmpty();
    }

    @Test
    void apiStaysPublicWithoutCsrfAndIsAuditedAsApi() {
        client.post().uri("/api/v1/es/franquicias").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Via API\"}").exchange().expectStatus().isCreated();

        assertThat(auditLogs()).singleElement().satisfies(log -> assertThat(log.actor()).isEqualTo("api"));
    }
}
