package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.test.StepVerifier;

class RealtimeFallbackIntegrationTest extends MongoIntegrationTest {

    @DynamicPropertySource
    static void unreachableRedis(DynamicPropertyRegistry registry) {
        registry.add("app.events.redis-enabled", () -> "true");
        registry.add("app.cache.enabled", () -> "true");
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("spring.data.redis.port", () -> "1");
    }

    @Test
    void eventsStillReachLocalSubscribersAndRequestsSucceedWhenRedisIsDown() {
        FranchiseTree tree = FranchiseTree.create(client, "rt-no-redis", 20);

        StepVerifier.create(SseSubscription.open(port, tree.franchiseUri() + "/events"))
                .expectNextMatches(SseSubscription::isHeartbeat)
                .then(() -> client.post().uri(tree.productUri() + "/stock/movements").contentType(MediaType.APPLICATION_JSON)
                        .bodyValue("{\"delta\":-4}").exchange()
                        .expectStatus().isOk()
                        .expectBody().jsonPath("$.stock").isEqualTo(16))
                .assertNext(event -> {
                    assertThat(event.event()).isEqualTo("UPDATE");
                    assertThat(event.data().get("stock").asInt()).isEqualTo(16);
                })
                .thenCancel()
                .verify(Duration.ofSeconds(15));
    }
}
