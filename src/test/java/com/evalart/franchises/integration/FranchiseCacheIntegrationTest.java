package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.MediaType;

class FranchiseCacheIntegrationTest extends RedisIntegrationTest {

    @Autowired ReactiveStringRedisTemplate redis;
    @Autowired MeterRegistry meters;

    private double requests(String cache, String result) {
        return meters.counter("franchises.cache.requests", "cache", cache, "result", result).count();
    }

    private boolean cached(String key) {
        return Boolean.TRUE.equals(redis.hasKey(key).block(Duration.ofSeconds(5)));
    }

    private Duration ttlOf(String key) {
        return redis.getExpire(key).block(Duration.ofSeconds(5));
    }

    @Test
    void secondDetailReadIsServedFromRedisWithTtl() {
        FranchiseTree tree = FranchiseTree.create(client, "cache-hit", 10);
        String key = "franchises:detail:" + tree.franchiseId();
        double hitsBefore = requests("detail", "hit");
        double missesBefore = requests("detail", "miss");

        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk();
        assertThat(cached(key)).isTrue();
        assertThat(ttlOf(key)).isPositive().isLessThanOrEqualTo(Duration.ofMinutes(10));
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.branches[0].products[0].stock").isEqualTo(10);

        assertThat(requests("detail", "miss") - missesBefore).isEqualTo(1);
        assertThat(requests("detail", "hit") - hitsBefore).isEqualTo(1);
    }

    @Test
    void cachedEntryIsLanguageAgnostic() {
        FranchiseTree tree = FranchiseTree.create(client, "cache-lang", 3);

        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("Franchise cache-lang");
        client.get().uri("/api/v1/es/franquicias/" + tree.franchiseId()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("Franquicia cache-lang");
    }

    @Test
    void topStockIsCachedAndStockMovementEvictsBeforeResponse() {
        FranchiseTree tree = FranchiseTree.create(client, "cache-top", 40);
        String topKey = "franchises:top-stock:" + tree.franchiseId();
        String detailKey = "franchises:detail:" + tree.franchiseId();
        String topUri = tree.franchiseUri() + "/top-stock-products";

        client.get().uri(topUri).exchange().expectStatus().isOk().expectBody().jsonPath("$[0].stock").isEqualTo(40);
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk();
        assertThat(cached(topKey)).isTrue();
        assertThat(cached(detailKey)).isTrue();

        client.post().uri(tree.productUri() + "/stock/movements").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"delta\":-15}").exchange().expectStatus().isOk();

        assertThat(cached(topKey)).isFalse();
        assertThat(cached(detailKey)).isFalse();
        client.get().uri(topUri).exchange().expectStatus().isOk().expectBody().jsonPath("$[0].stock").isEqualTo(25);
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.branches[0].products[0].stock").isEqualTo(25);
    }

    @Test
    void everyKindOfMutationEvictsTheFranchiseEntries() {
        FranchiseTree tree = FranchiseTree.create(client, "cache-evict", 5);
        String detailKey = "franchises:detail:" + tree.franchiseId();
        String json = "{\"es_name\":\"Renombrado\"}";

        Runnable warm = () -> client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk();

        warm.run();
        client.patch().uri(tree.productUri()).contentType(MediaType.APPLICATION_JSON).bodyValue(json).exchange().expectStatus().isOk();
        assertThat(cached(detailKey)).as("product rename").isFalse();

        warm.run();
        client.patch().uri(tree.branchUri()).contentType(MediaType.APPLICATION_JSON).bodyValue(json).exchange().expectStatus().isOk();
        assertThat(cached(detailKey)).as("branch rename").isFalse();

        warm.run();
        client.patch().uri(tree.productUri() + "/stock").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"stock\":9}").exchange().expectStatus().isOk();
        assertThat(cached(detailKey)).as("absolute stock set").isFalse();

        warm.run();
        client.post().uri(tree.branchUri() + "/products").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"es_name\":\"Nuevo\"}").exchange().expectStatus().isCreated();
        assertThat(cached(detailKey)).as("product create").isFalse();

        warm.run();
        client.delete().uri(tree.productUri()).exchange().expectStatus().isNoContent();
        assertThat(cached(detailKey)).as("product delete").isFalse();

        warm.run();
        client.post().uri(tree.productUri() + "/restore").exchange().expectStatus().isOk();
        assertThat(cached(detailKey)).as("product restore").isFalse();

        warm.run();
        client.delete().uri(tree.branchUri()).exchange().expectStatus().isNoContent();
        assertThat(cached(detailKey)).as("branch delete cascade").isFalse();
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.branches.length()").isEqualTo(0);

        warm.run();
        client.post().uri(tree.branchUri() + "/restore").exchange().expectStatus().isOk();
        assertThat(cached(detailKey)).as("branch restore").isFalse();

        warm.run();
        client.patch().uri(tree.franchiseUri()).contentType(MediaType.APPLICATION_JSON).bodyValue(json).exchange().expectStatus().isOk();
        assertThat(cached(detailKey)).as("franchise rename").isFalse();

        warm.run();
        client.delete().uri(tree.franchiseUri()).exchange().expectStatus().isNoContent();
        assertThat(cached(detailKey)).as("franchise delete cascade").isFalse();
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isNotFound();

        client.post().uri(tree.franchiseUri() + "/restore").exchange().expectStatus().isOk();
        client.get().uri(tree.franchiseUri()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.branches[0].products.length()").isEqualTo(2);
    }
}
