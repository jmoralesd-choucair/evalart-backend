package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class FranchiseCacheFallbackIntegrationTest extends MongoIntegrationTest {

    private static final String UNREACHABLE_REDIS_PORT = "1";

    @DynamicPropertySource
    static void unreachableRedis(DynamicPropertyRegistry registry) {
        registry.add("app.cache.enabled", () -> "true");
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("spring.data.redis.port", () -> UNREACHABLE_REDIS_PORT);
    }

    @Autowired MeterRegistry meters;

    @Test
    void apiKeepsWorkingWhenRedisIsDown() {
        FranchiseTree tree = FranchiseTree.create(client, "no-redis", 12);

        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.branches[0].products[0].stock").isEqualTo(12);
        client.get().uri(tree.franchiseUri() + "/top-stock-products").exchange().expectStatus().isOk();
        client.post().uri(tree.productUri() + "/stock/movements").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"delta\":-2}").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.stock").isEqualTo(10);
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.branches[0].products[0].stock").isEqualTo(10);

        assertThat(meters.counter("franchises.cache.requests", "cache", "detail", "result", "miss").count()).isPositive();
        assertThat(meters.counter("franchises.cache.requests", "cache", "detail", "result", "hit").count()).isZero();
    }
}
