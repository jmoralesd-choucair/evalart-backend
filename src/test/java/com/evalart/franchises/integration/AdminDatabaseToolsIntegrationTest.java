package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {
        "app.admin.tools.mongo-express-url=http://localhost:18081",
        "app.admin.tools.redisinsight-url=http://localhost:15540"})
class AdminDatabaseToolsIntegrationTest extends MongoIntegrationTest {

    @Test
    void externalToolsCardLinksToTheConfiguredPublicUrls() {
        String html = client.get().uri("/admin/database").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(html).contains("Herramientas externas", "href=\"http://localhost:18081\"", "href=\"http://localhost:15540\"",
                "Mongo Express", "RedisInsight");
    }
}
