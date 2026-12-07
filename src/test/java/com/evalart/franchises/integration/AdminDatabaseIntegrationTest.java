package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.i18n.TranslatedName;
import com.evalart.franchises.service.BranchService;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AdminDatabaseIntegrationTest extends MongoIntegrationTest {

    @Autowired FranchiseService franchises;
    @Autowired BranchService branches;
    @Autowired ProductService products;

    private String page(String uri) {
        return client.get().uri(uri).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    }

    private Franchise franchiseWithProduct(String name) {
        Franchise franchise = franchises.create(TranslatedName.of(name, null)).block();
        var branch = branches.create(franchise.id(), TranslatedName.of("Sucursal Centro", null)).block();
        products.create(franchise.id(), branch.id(), TranslatedName.of("Hamburguesa Clásica", null), 7).block();
        return franchise;
    }

    @Test
    void overviewShowsCountsIndexesAndTheHumanReadableTtl() {
        Franchise corral = franchiseWithProduct("Hamburguesas El Corral");
        franchiseWithProduct("Pizzería Napolitana");
        franchises.delete(corral.id()).block();

        String html = page("/admin/database");

        assertThat(html).contains("franchises", "branches", "products", "audit_logs");
        assertThat(html).contains("deletedAt_ttl", "deletedAt: 1", "30 días", "audit_timestamp_desc", "timestamp: -1", "_id_");
        assertThat(html).containsPattern("<td class=\"num\">2</td>\\s*<td class=\"num\">1</td>\\s*<td class=\"num\">1</td>");
        assertThat(html).containsPattern("\\d+(\\.\\d)? (B|KB)");
    }

    @Test
    void overviewIsTranslatedToEnglish() {
        String html = page("/admin/database?lang=en");

        assertThat(html).contains("Database", "Indexes", "Expires after", "30 days", "Cache disabled — serving from MongoDB");
    }

    @Test
    void cacheDisabledIsShownAsAStateInsteadOfAnError() {
        String html = page("/admin/database");

        assertThat(html).contains("Caché desactivada — sirviendo desde MongoDB", "Aciertos", "Tasa de aciertos")
                .doesNotContain("Vaciar caché", "id=\"redis-keys\"");
    }

    @Test
    void dashboardLinksToTheDatabasePageAndSidebarListsIt() {
        franchiseWithProduct("Hamburguesas El Corral");

        String dashboard = page("/admin");

        assertThat(dashboard).contains("href=\"/admin/database\"", "Base de datos");
    }

    @Test
    void toolLinksAreHiddenWhenNoPublicUrlIsConfigured() {
        assertThat(page("/admin/database")).doesNotContain("Herramientas externas", "Mongo Express");
    }

    @Test
    void documentViewerPrintsPrettyJsonAndFiltersDeletedRecords() {
        Franchise kept = franchises.create(TranslatedName.of("Activa Uno", null)).block();
        Franchise removed = franchises.create(TranslatedName.of("Eliminada Dos", null)).block();
        franchises.delete(removed.id()).block();

        String everything = page("/admin/database/mongo/franchises");
        String onlyActive = page("/admin/database/mongo/franchises?filter=active");
        String onlyDeleted = page("/admin/database/mongo/franchises?filter=deleted");

        assertThat(everything).contains("Activa Uno", "Eliminada Dos", "&quot;es_name&quot;: &quot;Activa Uno&quot;");
        assertThat(onlyActive).contains("Activa Uno").doesNotContain("Eliminada Dos");
        assertThat(onlyDeleted).contains("Eliminada Dos").doesNotContain("Activa Uno");
        assertThat(kept.id()).isNotBlank();
    }

    @Test
    void documentViewerLooksUpASingleDocumentById() {
        Franchise first = franchises.create(TranslatedName.of("Primera", null)).block();
        franchises.create(TranslatedName.of("Segunda", null)).block();

        String found = page("/admin/database/mongo/franchises?id=" + first.id());
        String missing = page("/admin/database/mongo/franchises?id=000000000000000000000000");
        String notAnObjectId = page("/admin/database/mongo/franchises?id=no-such-id");

        assertThat(found).contains("Primera").doesNotContain("Segunda");
        assertThat(missing).contains("No hay documentos que coincidan");
        assertThat(notAnObjectId).contains("No hay documentos que coincidan");
    }

    @Test
    void documentViewerShowsOnlyTheLatestTwentyNewestFirst() {
        for (int i = 0; i < 25; i++) {
            franchises.create(TranslatedName.of("Franquicia %02d".formatted(i), null)).block();
        }

        String html = page("/admin/database/mongo/franchises");

        assertThat(html).contains("Franquicia 24", "Franquicia 05").doesNotContain("Franquicia 04", "Franquicia 00");
    }

    @Test
    void auditLogsAreViewableButHaveNoDeletedFilter() {
        franchiseWithProduct("Hamburguesas El Corral");

        String html = page("/admin/database/mongo/audit_logs");

        assertThat(html).contains("&quot;entityType&quot;: &quot;Franchise&quot;").doesNotContain("Solo eliminados");
    }

    @Test
    void collectionsOutsideTheWhitelistAreNotFound() {
        client.get().uri("/admin/database/mongo/system.users").exchange().expectStatus().isNotFound();
        client.get().uri("/admin/database/mongo/admin").exchange().expectStatus().isNotFound();
        client.get().uri("/admin/database/mongo/FRANCHISES").exchange().expectStatus().isNotFound();
    }

    @Test
    void cacheKeyViewerRefusesKeysOutsideTheFranchiseNamespaceAndWorksWithoutRedis() {
        client.get().uri("/admin/database/redis/key?name=other:key").exchange().expectStatus().isNotFound();
        client.get().uri("/admin/database/redis/key").exchange().expectStatus().isBadRequest();
    }
}
