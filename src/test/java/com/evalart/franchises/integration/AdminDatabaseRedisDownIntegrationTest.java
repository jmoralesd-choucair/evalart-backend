package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;

import com.evalart.franchises.audit.AuditLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

class AdminDatabaseRedisDownIntegrationTest extends MongoIntegrationTest {

    private static final String UNREACHABLE_REDIS_PORT = "1";

    @DynamicPropertySource
    static void unreachableRedis(DynamicPropertyRegistry registry) {
        registry.add("app.cache.enabled", () -> "true");
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("spring.data.redis.port", () -> UNREACHABLE_REDIS_PORT);
    }

    @Autowired ApplicationContext context;

    @Test
    void pageStillRendersWithAClearFallbackStateAndMongoData() {
        String html = client.get().uri("/admin/database").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(html).contains("Redis no disponible — sirviendo desde MongoDB", "audit_logs", "deletedAt_ttl")
                .doesNotContain("Vaciar caché", "id=\"redis-keys\"");
    }

    @Test
    void englishPageExplainsTheFallbackToo() {
        String html = client.get().uri("/admin/database?lang=en").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(html).contains("Redis unavailable — serving from MongoDB");
    }

    @Test
    void flushExplainsThatRedisIsUnavailableAndAuditsNothing() {
        WebTestClient panel = WebTestClient.bindToApplicationContext(context).apply(springSecurity()).configureClient().build().mutateWith(csrf());

        EntityExchangeResult<byte[]> flushed = panel.post().uri("/admin/database/redis/flush").exchange()
                .expectStatus().is3xxRedirection().expectBody().returnResult();

        ResponseCookie session = flushed.getResponseCookies().getFirst("SESSION");
        String landing = panel.get().uri(flushed.getResponseHeaders().getFirst(HttpHeaders.LOCATION))
                .cookie("SESSION", session.getValue()).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
        assertThat(landing).contains("flash-error", "Redis no está disponible");
        assertThat(mongo.findAll(AuditLog.class).collectList().block()).isEmpty();
    }
}
