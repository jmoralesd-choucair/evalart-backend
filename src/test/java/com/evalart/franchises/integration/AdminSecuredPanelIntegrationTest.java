package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockUser;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLog;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.i18n.TranslatedName;
import com.evalart.franchises.service.BranchService;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.ProductService;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;

@TestPropertySource(properties = "app.admin.auth-enabled=true")
class AdminSecuredPanelIntegrationTest extends MongoIntegrationTest {

    @Autowired ApplicationContext context;
    @Autowired FranchiseService franchises;
    @Autowired BranchService branches;
    @Autowired ProductService products;

    WebTestClient admin;
    WebTestClient anonymous;

    @BeforeEach
    void bindClients() {
        anonymous = WebTestClient.bindToApplicationContext(context).apply(springSecurity()).configureClient().build();
        admin = anonymous.mutateWith(mockUser("maria").roles("ADMIN")).mutateWith(csrf());
    }

    private Franchise franchise(String es, String en) {
        return franchises.create(TranslatedName.of(es, en)).block();
    }

    private Branch branch(Franchise franchise, String es) {
        return branches.create(franchise.id(), TranslatedName.of(es, null)).block();
    }

    private Product product(Branch branch, String es, int stock) {
        return products.create(branch.franchiseId(), branch.id(), TranslatedName.of(es, null), stock).block();
    }

    private String page(WebTestClient client, String uri) {
        return client.get().uri(uri).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    }

    private EntityExchangeResult<byte[]> post(WebTestClient client, String uri, MultiValueMap<String, String> form) {
        return client.post().uri(uri).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form)).exchange().expectBody().returnResult();
    }

    private static MultiValueMap<String, String> form(String... pairs) {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            form.add(pairs[i], pairs[i + 1]);
        }
        return form;
    }

    private String followFlash(EntityExchangeResult<byte[]> redirect, String sessionCookieName) {
        ResponseCookie session = redirect.getResponseCookies().getFirst(sessionCookieName);
        String location = redirect.getResponseHeaders().getFirst(HttpHeaders.LOCATION);
        return admin.get().uri(location).cookie(sessionCookieName, session.getValue())
                .exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    }

    private List<AuditLog> auditLogs() {
        return mongo.findAll(AuditLog.class).collectList().block();
    }

    @Test
    void anonymousAdminRequestsRedirectToTheLoginPage() {
        anonymous.get().uri("/admin").exchange().expectStatus().is3xxRedirection()
                .expectHeader().value(HttpHeaders.LOCATION, location -> assertThat(location).endsWith("/admin/login"));
        anonymous.get().uri("/admin/franchises").exchange().expectStatus().is3xxRedirection();
    }

    @Test
    void loginPageAndAssetsArePublicAndFormCarriesACsrfToken() {
        String login = page(anonymous, "/admin/login");

        assertThat(login).contains("name=\"username\"", "name=\"password\"", "name=\"_csrf\"", "/admin/admin.css");
        anonymous.get().uri("/admin/admin.css").exchange().expectStatus().isOk();
        anonymous.get().uri("/admin/live.js").exchange().expectStatus().isOk();
    }

    @Test
    void apiAndDocumentationStayPublicWithoutCsrf() {
        anonymous.get().uri("/api/v1/es/franquicias").exchange().expectStatus().isOk();
        anonymous.get().uri("/v3/api-docs").exchange().expectStatus().isOk();
        anonymous.get().uri("/actuator/health").exchange().expectStatus().isOk();
        anonymous.post().uri("/api/v1/es/franquicias").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Sin sesion\"}").exchange().expectStatus().isCreated();
    }

    @Test
    void adminPostWithoutCsrfTokenIsRejected() {
        anonymous.mutateWith(mockUser("maria")).post().uri("/admin/franchises")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form("esName", "Sin token"))).exchange()
                .expectStatus().isForbidden();

        assertThat(mongo.findAll(Franchise.class).collectList().block()).isEmpty();
    }

    @Test
    void formLoginWithTheScrapedCsrfTokenGrantsAccessToThePanel() {
        WebTestClient real = client;
        EntityExchangeResult<String> loginPage = real.get().uri("/admin/login").exchange()
                .expectStatus().isOk().expectBody(String.class).returnResult();
        Matcher token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(loginPage.getResponseBody());
        assertThat(token.find()).isTrue();
        ResponseCookie sessionCookie = loginPage.getResponseCookies().getFirst("SESSION");

        var attempt = real.post().uri("/admin/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .cookie("SESSION", sessionCookie.getValue())
                .body(BodyInserters.fromFormData(form("username", "admin", "password", "admin12345", "_csrf", token.group(1))))
                .exchange().expectStatus().is3xxRedirection().expectBody().returnResult();
        assertThat(attempt.getResponseHeaders().getFirst(HttpHeaders.LOCATION)).endsWith("/admin");
        ResponseCookie authenticated = attempt.getResponseCookies().getFirst("SESSION");

        real.get().uri("/admin").cookie("SESSION", authenticated.getValue()).exchange().expectStatus().isOk();
    }

    @Test
    void wrongCredentialsAreSentBackToTheLoginPage() {
        EntityExchangeResult<String> loginPage = client.get().uri("/admin/login").exchange()
                .expectStatus().isOk().expectBody(String.class).returnResult();
        Matcher token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(loginPage.getResponseBody());
        assertThat(token.find()).isTrue();

        client.post().uri("/admin/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .cookie("SESSION", loginPage.getResponseCookies().getFirst("SESSION").getValue())
                .body(BodyInserters.fromFormData(form("username", "admin", "password", "nope", "_csrf", token.group(1))))
                .exchange().expectStatus().is3xxRedirection()
                .expectHeader().value(HttpHeaders.LOCATION, location -> assertThat(location).endsWith("/admin/login?error"));
    }

    @Test
    void everyPageRendersForAnAuthenticatedUser() {
        Franchise corral = franchise("Hamburguesas El Corral", "El Corral Burgers");
        Branch centro = branch(corral, "Sucursal Centro");
        Product clasica = product(centro, "Hamburguesa Clásica", 25);
        String productBase = "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/products/" + clasica.id();

        assertThat(page(admin, "/admin")).contains("Actividad reciente", "maria", "Hamburguesas El Corral");
        assertThat(page(admin, "/admin/franchises")).contains("Hamburguesas El Corral");
        assertThat(page(admin, "/admin/franchises?q=corral")).contains("Hamburguesas El Corral");
        assertThat(page(admin, "/admin/franchises?q=zzz")).doesNotContain("Hamburguesas El Corral");
        assertThat(page(admin, "/admin/franchises/new")).contains("name=\"esName\"", "name=\"_csrf\"");
        assertThat(page(admin, "/admin/franchises/" + corral.id())).contains("Sucursal Centro", "data-entity-id=\"" + centro.id() + "\"");
        assertThat(page(admin, "/admin/franchises/" + corral.id() + "/edit")).contains("El Corral Burgers");
        assertThat(page(admin, "/admin/franchises/" + corral.id() + "/delete")).contains("1 sucursales", "1 productos");
        assertThat(page(admin, "/admin/franchises/" + corral.id() + "/branches/new")).contains("name=\"esName\"");
        assertThat(page(admin, "/admin/franchises/" + corral.id() + "/branches/" + centro.id()))
                .contains("Hamburguesa Clásica", "data-field=\"stock\"", ">25<");
        assertThat(page(admin, "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/edit")).contains("Sucursal Centro");
        assertThat(page(admin, "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/delete")).contains("1 productos");
        assertThat(page(admin, productBase + "/edit")).contains("name=\"version\"", "name=\"delta\"", "/stock", "/movements");
        assertThat(page(admin, productBase + "/delete")).contains("Hamburguesa Clásica");
        assertThat(page(admin, "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/products/new")).contains("name=\"stock\"");
        assertThat(page(admin, "/admin/trash")).contains("La papelera está vacía");
        assertThat(page(admin, "/admin/audit")).contains("CREATE", "Hamburguesa Clásica");
        assertThat(page(admin, "/admin/translations")).contains("Traducciones", "Franquicias", "Sucursales", "Productos");
    }

    @Test
    void panelLanguageIsSwitchedWithTheQueryParameterAndRemembered() {
        var switched = admin.get().uri("/admin?lang=en").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult();

        assertThat(switched.getResponseBody()).contains("Recent activity", "Dashboard");
        ResponseCookie cookie = switched.getResponseCookies().getFirst("admin_lang");
        assertThat(cookie.getValue()).isEqualTo("en");
        assertThat(admin.get().uri("/admin").cookie("admin_lang", "en").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).contains("Recent activity");
        assertThat(page(admin, "/admin")).contains("Actividad reciente");
    }

    @Test
    void entityNamesFollowThePanelLanguageWithSpanishFallback() {
        Franchise withEnglish = franchise("Hamburguesas El Corral", "El Corral Burgers");
        franchise("Pizzería Napolitana", null);

        String english = admin.get().uri("/admin/franchises?lang=en").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(english).contains("El Corral Burgers", "Pizzería Napolitana").doesNotContain(">Hamburguesas El Corral<");
        assertThat(withEnglish.enName()).isEqualTo("El Corral Burgers");
    }

    @Test
    void panelActionsAreAuditedWithTheSignedInUsername() {
        EntityExchangeResult<byte[]> created = post(admin, "/admin/franchises", form("esName", "Pollo Brasa", "enName", "Roast Chicken"));
        String franchiseId = created.getResponseHeaders().getFirst(HttpHeaders.LOCATION).replace("/admin/franchises/", "");

        post(admin, "/admin/franchises/" + franchiseId + "/edit", form("esName", "Pollo a la Brasa", "enName", "Roast Chicken"));
        post(admin, "/admin/franchises/" + franchiseId + "/delete", form());

        List<AuditLog> logs = auditLogs();
        assertThat(logs).extracting(AuditLog::action)
                .containsExactlyInAnyOrder(AuditAction.CREATE, AuditAction.UPDATE, AuditAction.DELETE);
        assertThat(logs).extracting(AuditLog::actor).containsOnly("maria");
    }

    @Test
    void apiMutationsStillRecordTheApiActor() {
        client.post().uri("/api/v1/es/franquicias").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"es_name\":\"Via API\"}").exchange().expectStatus().isCreated();

        assertThat(auditLogs()).extracting(AuditLog::actor).containsOnly("api");
    }

    @Test
    void createBranchAndProductThroughThePanel() {
        Franchise corral = franchise("Hamburguesas El Corral", null);
        var branchResult = post(admin, "/admin/franchises/" + corral.id() + "/branches", form("esName", "Sucursal Norte", "enName", ""));
        String branchLocation = branchResult.getResponseHeaders().getFirst(HttpHeaders.LOCATION);
        assertThat(branchLocation).startsWith("/admin/franchises/" + corral.id() + "/branches/");

        post(admin, branchLocation + "/products", form("esName", "Malteada", "enName", "Shake", "stock", "12"));

        List<Product> saved = mongo.findAll(Product.class).collectList().block();
        assertThat(saved).singleElement().satisfies(product -> {
            assertThat(product.esName()).isEqualTo("Malteada");
            assertThat(product.enName()).isEqualTo("Shake");
            assertThat(product.stock()).isEqualTo(12);
        });
        assertThat(page(admin, branchLocation)).contains("Malteada");
    }

    @Test
    void staleStockVersionShowsAFlashMessageInsteadOfAServerError() {
        Franchise corral = franchise("Hamburguesas El Corral", null);
        Branch centro = branch(corral, "Sucursal Centro");
        Product clasica = product(centro, "Hamburguesa Clásica", 25);
        String base = "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/products/" + clasica.id();
        post(admin, base + "/stock", form("stock", "40", "version", String.valueOf(clasica.version())));

        EntityExchangeResult<byte[]> stale = post(admin, base + "/stock", form("stock", "99", "version", String.valueOf(clasica.version())));

        assertThat(stale.getStatus().value()).isEqualTo(303);
        assertThat(stale.getResponseHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo("/admin");
        assertThat(followFlash(stale, "SESSION")).contains("flash-error", "modificado por otro usuario", "valor actual 40");
        assertThat(mongo.findAll(Product.class).collectList().block()).singleElement()
                .satisfies(product -> assertThat(product.stock()).isEqualTo(40));
    }

    @Test
    void insufficientStockMovementShowsTheLocalizedMessageAndIsAudited() {
        Franchise corral = franchise("Hamburguesas El Corral", null);
        Branch centro = branch(corral, "Sucursal Centro");
        Product clasica = product(centro, "Hamburguesa Clásica", 100);
        String base = "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/products/" + clasica.id();
        post(admin, base + "/movements", form("delta", "-85"));

        EntityExchangeResult<byte[]> rejected = post(admin, base + "/movements", form("delta", "-20"));

        assertThat(followFlash(rejected, "SESSION"))
                .contains("flash-error", "Stock insuficiente: solo quedan 15 unidades disponibles");
        assertThat(auditLogs()).extracting(AuditLog::action).contains(AuditAction.STOCK_REJECTED);
        assertThat(auditLogs()).filteredOn(log -> log.action() == AuditAction.STOCK_REJECTED)
                .singleElement().satisfies(log -> assertThat(log.actor()).isEqualTo("maria"));
    }

    @Test
    void insufficientStockMessageIsEnglishWhenThePanelIsInEnglish() {
        Franchise corral = franchise("Hamburguesas El Corral", null);
        Branch centro = branch(corral, "Sucursal Centro");
        Product clasica = product(centro, "Hamburguesa Clásica", 3);
        String base = "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/products/" + clasica.id();

        EntityExchangeResult<byte[]> rejected = admin.post().uri(base + "/movements").cookie("admin_lang", "en")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form("delta", "-10"))).exchange().expectBody().returnResult();

        String body = admin.get().uri("/admin").cookie("admin_lang", "en")
                .cookie("SESSION", rejected.getResponseCookies().getFirst("SESSION").getValue())
                .exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
        assertThat(body).contains("Insufficient stock: only 3 units available, 10 requested.");
    }

    @Test
    void invalidFormInputIsReportedAsFlashNotAsAnErrorPage() {
        Franchise corral = franchise("Hamburguesas El Corral", null);
        Branch centro = branch(corral, "Sucursal Centro");
        Product clasica = product(centro, "Hamburguesa Clásica", 5);
        String base = "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/products/" + clasica.id();

        EntityExchangeResult<byte[]> blankName = post(admin, "/admin/franchises", form("esName", "  ", "enName", ""));
        EntityExchangeResult<byte[]> notANumber = post(admin, base + "/movements", form("delta", "abc"));
        EntityExchangeResult<byte[]> duplicate = post(admin, "/admin/franchises", form("esName", "hamburguesas el corral"));

        assertThat(followFlash(blankName, "SESSION")).contains("El nombre en español es obligatorio");
        assertThat(followFlash(notANumber, "SESSION")).contains("Los datos enviados no son válidos");
        assertThat(followFlash(duplicate, "SESSION")).contains("ya existe");
    }

    @Test
    void unknownEntityRedirectsToTheDashboardWithAFlash() {
        var missing = admin.get().uri("/admin/franchises/000000000000000000000000").exchange()
                .expectStatus().isSeeOther().expectBody().returnResult();

        assertThat(missing.getResponseHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo("/admin");
        assertThat(followFlash(missing, "SESSION")).contains("flash-error", "no existe");
    }

    @Test
    void deletedItemsAppearInTheTrashAndCanBeRestoredWithConflictsExplained() {
        Franchise corral = franchise("Hamburguesas El Corral", null);
        Branch centro = branch(corral, "Sucursal Centro");
        product(centro, "Hamburguesa Clásica", 25);

        post(admin, "/admin/franchises/" + corral.id() + "/branches/" + centro.id() + "/delete", form());
        String trash = page(admin, "/admin/trash");
        assertThat(trash).contains("Sucursal Centro", "Hamburguesa Clásica", "Hamburguesas El Corral", "30", "Restaurar");

        post(admin, "/admin/franchises/" + corral.id() + "/delete", form());
        Product trashedProduct = mongo.findAll(Product.class).collectList().block().get(0);
        EntityExchangeResult<byte[]> conflict = post(admin, "/admin/trash/franchises/" + corral.id() + "/branches/" + centro.id()
                + "/products/" + trashedProduct.id() + "/restore", form());
        assertThat(followFlash(conflict, "SESSION")).contains("flash-error", "restáurelo");

        post(admin, "/admin/trash/franchises/" + corral.id() + "/restore", form());
        assertThat(franchises.findActiveById(corral.id()).block().deletedAt()).isNull();
        assertThat(page(admin, "/admin/trash")).contains("Sucursal Centro");
    }

    @Test
    void auditLogIsFilterableAndShowsReadableDiffs() {
        Franchise corral = franchise("Hamburguesas El Corral", null);
        franchises.rename(corral.id(), TranslatedName.of("Hamburguesas El Corral", "El Corral Burgers")).block();

        String filtered = page(admin, "/admin/audit?entityType=Franchise&action=UPDATE&actor=api&entityId=" + corral.id());

        assertThat(filtered).contains("UPDATE", "en_name", "El Corral Burgers", "class=\"diff\"");
        assertThat(page(admin, "/admin/audit?action=DELETE")).contains("No hay registros");
        assertThat(page(admin, "/admin/audit?actor=nobody")).contains("No hay registros");
    }

    @Test
    void auditLogIsPaginatedTwentyFivePerPageNewestFirst() {
        for (int i = 0; i < 30; i++) {
            franchise("Franquicia %02d".formatted(i), null);
        }

        String first = page(admin, "/admin/audit");
        String second = page(admin, "/admin/audit?page=1");

        assertThat(first).contains("Franquicia 29").doesNotContain("Franquicia 00").contains("Página 1 de 2");
        assertThat(second).contains("Franquicia 00").doesNotContain("Franquicia 29");
    }

    @Test
    void translationsPageListsRecordsWithoutEnglishNameAndSavesThemThroughTheService() {
        Franchise translated = franchise("Hamburguesas El Corral", "El Corral Burgers");
        Franchise missing = franchise("Pizzería Napolitana", null);

        String onlyMissing = page(admin, "/admin/translations?type=franchises&filter=missing");
        assertThat(onlyMissing).contains("Pizzería Napolitana", "50%").doesNotContain("value=\"El Corral Burgers\"");
        assertThat(page(admin, "/admin/translations?type=franchises&filter=all")).contains("Hamburguesas El Corral", "Pizzería Napolitana");

        post(admin, "/admin/translations/franchises/" + missing.id() + "?filter=missing", form("enName", "Neapolitan Pizzeria"));

        assertThat(franchises.findActiveById(missing.id()).block().enName()).isEqualTo("Neapolitan Pizzeria");
        assertThat(page(admin, "/admin/translations?type=franchises&filter=missing")).doesNotContain("Pizzería Napolitana");
        assertThat(auditLogs()).filteredOn(log -> log.action() == AuditAction.UPDATE).singleElement()
                .satisfies(log -> assertThat(log.actor()).isEqualTo("maria"));
        assertThat(translated.enName()).isNotNull();
    }

    @Test
    void translationsPageHandlesBranchesAndProductsWithTheirParents() {
        Franchise corral = franchise("Hamburguesas El Corral", "El Corral Burgers");
        Branch centro = branch(corral, "Sucursal Centro");
        Product clasica = product(centro, "Hamburguesa Clásica", 3);

        assertThat(page(admin, "/admin/translations?type=branches")).contains("Sucursal Centro", "Hamburguesas El Corral");
        assertThat(page(admin, "/admin/translations?type=products")).contains("Hamburguesa Clásica", "Sucursal Centro");

        post(admin, "/admin/translations/products/" + clasica.id() + "?filter=missing",
                form("franchiseId", corral.id(), "branchId", centro.id(), "enName", "Classic Burger"));

        assertThat(products.findActiveById(corral.id(), centro.id(), clasica.id()).block().enName()).isEqualTo("Classic Burger");
    }

    @Test
    void blankTranslationIsRejectedWithAFlash() {
        Franchise missing = franchise("Pizzería Napolitana", null);

        EntityExchangeResult<byte[]> blank = post(admin, "/admin/translations/franchises/" + missing.id(), form("enName", " "));

        assertThat(followFlash(blank, "SESSION")).contains("Escribe el nombre en inglés");
        assertThat(mongo.findAll(Franchise.class).collectList().block()).singleElement()
                .satisfies(franchise -> assertThat(franchise.enName()).isNull());
    }

    @Test
    void logoutEndsTheSessionAndRedirectsToTheLoginPage() {
        admin.post().uri("/admin/logout").exchange().expectStatus().is3xxRedirection()
                .expectHeader().value(HttpHeaders.LOCATION, location -> assertThat(location).endsWith("/admin/login?logout"));
    }
}
