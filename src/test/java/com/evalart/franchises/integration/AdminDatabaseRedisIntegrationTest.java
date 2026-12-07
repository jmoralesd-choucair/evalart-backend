package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLog;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

class AdminDatabaseRedisIntegrationTest extends RedisIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(5);

    @Autowired ApplicationContext context;
    @Autowired ReactiveStringRedisTemplate redis;

    WebTestClient panel;

    @BeforeEach
    void cleanRedis() {
        panel = WebTestClient.bindToApplicationContext(context).apply(springSecurity()).configureClient().build().mutateWith(csrf());
        redis.scan().flatMap(redis::delete).blockLast(WAIT);
    }

    private String page(String uri) {
        return client.get().uri(uri).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    }

    @Test
    void listsCachedKeysWithTypeTtlAndSizeAndShowsTheCounters() {
        FranchiseTree tree = FranchiseTree.create(client, "keys", 9);
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk();
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk();
        client.get().uri(tree.franchiseUri() + "/top-stock-products").exchange().expectStatus().isOk();

        String html = page("/admin/database");

        assertThat(html).contains("franchises:detail:" + tree.franchiseId(), "franchises:top-stock:" + tree.franchiseId(), "string",
                "Redis conectado", "Vaciar caché", "Claves en caché (2)");
        assertThat(html).containsPattern("\\d+m \\d+s").containsPattern("\\d+(\\.\\d)? (B|KB)");
        assertThat(html).doesNotContain("Redis no disponible");
    }

    @Test
    void clickingAKeyShowsItsCachedJsonPrettyPrinted() {
        FranchiseTree tree = FranchiseTree.create(client, "view", 4);
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk();

        String html = page("/admin/database/redis/key?name=franchises:detail:" + tree.franchiseId());

        assertThat(html).contains("franchises:detail:" + tree.franchiseId(), "string", "&quot;stock&quot; : 4");
    }

    @Test
    void unknownOrForeignKeysAreNotFound() {
        redis.opsForValue().set("other:secret", "x").block(WAIT);

        client.get().uri("/admin/database/redis/key?name=franchises:detail:missing").exchange().expectStatus().isNotFound();
        client.get().uri("/admin/database/redis/key?name=other:secret").exchange().expectStatus().isNotFound();
    }

    @Test
    void flushRemovesOnlyFranchiseKeysAuditsItAndReportsTheCount() {
        FranchiseTree tree = FranchiseTree.create(client, "flush", 2);
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk();
        client.get().uri(tree.franchiseUri() + "/top-stock-products").exchange().expectStatus().isOk();
        redis.opsForValue().set("other:keep", "me").block(WAIT);

        EntityExchangeResult<byte[]> flushed = panel.post().uri("/admin/database/redis/flush").exchange()
                .expectStatus().is3xxRedirection().expectBody().returnResult();

        assertThat(redis.hasKey("franchises:detail:" + tree.franchiseId()).block(WAIT)).isFalse();
        assertThat(redis.hasKey("franchises:top-stock:" + tree.franchiseId()).block(WAIT)).isFalse();
        assertThat(redis.hasKey("other:keep").block(WAIT)).isTrue();
        List<AuditLog> purges = mongo.findAll(AuditLog.class).filter(log -> log.action() == AuditAction.PURGE).collectList().block();
        assertThat(purges).singleElement().satisfies(log -> {
            assertThat(log.entityType()).isEqualTo("Cache");
            assertThat(log.actor()).isEqualTo("panel");
            assertThat(log.changes()).containsEntry("keysRemoved", 2L);
        });
        ResponseCookie session = flushed.getResponseCookies().getFirst("SESSION");
        String landing = panel.get().uri(flushed.getResponseHeaders().getFirst(HttpHeaders.LOCATION))
                .cookie("SESSION", session.getValue()).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
        assertThat(landing).contains("flash-success", "2 claves eliminadas");
        assertThat(page("/admin/audit?entityType=Cache")).contains("PURGE", "keysRemoved");
    }

    @Test
    void flushWithoutCsrfTokenIsRejected() {
        WebTestClient noCsrf = WebTestClient.bindToApplicationContext(context).apply(springSecurity()).configureClient().build();

        noCsrf.post().uri("/admin/database/redis/flush").exchange().expectStatus().isForbidden();
    }
}
