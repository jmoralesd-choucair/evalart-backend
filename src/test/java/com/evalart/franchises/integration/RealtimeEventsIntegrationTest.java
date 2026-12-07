package com.evalart.franchises.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.event.ChangeEventStream;
import com.evalart.franchises.event.EntityChangedEvent;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import reactor.test.StepVerifier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class RealtimeEventsIntegrationTest extends RedisIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Autowired ReactiveStringRedisTemplate redis;
    @Autowired JsonMapper json;

    private void move(FranchiseTree tree, int delta) {
        client.post().uri(tree.productUri() + "/stock/movements").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"delta\":" + delta + "}").exchange();
    }

    @Test
    void stockMovementIsReceivedBySubscribersOfThatFranchiseOnly() {
        FranchiseTree watched = FranchiseTree.create(client, "rt-watched", 50);
        FranchiseTree other = FranchiseTree.create(client, "rt-other", 50);

        StepVerifier.create(SseSubscription.open(port, watched.franchiseUri() + "/events"))
                .expectNextMatches(SseSubscription::isHeartbeat)
                .then(() -> {
                    move(other, -5);
                    move(watched, -8);
                })
                .assertNext(event -> {
                    assertThat(event.event()).isEqualTo("UPDATE");
                    assertThat(event.id()).isNotBlank();
                    assertThat(event.data().get("franchiseId").asText()).isEqualTo(watched.franchiseId());
                    assertThat(event.data().get("entityType").asText()).isEqualTo("Product");
                    assertThat(event.data().get("entityId").asText()).isEqualTo(watched.productId());
                    assertThat(event.data().get("stock").asInt()).isEqualTo(42);
                    assertThat(event.data().get("name").asText()).isEqualTo("Producto rt-watched");
                })
                .thenCancel()
                .verify(TIMEOUT);
    }

    @Test
    void rejectedMovementsEmitNothing() {
        FranchiseTree tree = FranchiseTree.create(client, "rt-rejected", 5);

        StepVerifier.create(SseSubscription.open(port, "/api/v1/es/franquicias/" + tree.franchiseId() + "/eventos"))
                .expectNextMatches(SseSubscription::isHeartbeat)
                .then(() -> {
                    move(tree, -100);
                    move(tree, -1);
                })
                .assertNext(event -> assertThat(event.data().get("stock").asInt()).isEqualTo(4))
                .thenCancel()
                .verify(TIMEOUT);
    }

    @Test
    void createRenameDeleteAndRestoreCascadeAreAllPublishedInOrder() {
        FranchiseTree[] tree = new FranchiseTree[1];

        StepVerifier.create(SseSubscription.open(port, "/api/v1/en/events"))
                .expectNextMatches(SseSubscription::isHeartbeat)
                .then(() -> tree[0] = FranchiseTree.create(client, "rt-lifecycle", 3))
                .expectNextMatches(event -> is(event, "CREATE", "Franchise"))
                .expectNextMatches(event -> is(event, "CREATE", "Branch"))
                .expectNextMatches(event -> is(event, "CREATE", "Product") && event.data().get("stock").asInt() == 3)
                .then(() -> client.patch().uri(tree[0].franchiseUri()).contentType(MediaType.APPLICATION_JSON)
                        .bodyValue("{\"es_name\":\"Renombrada\",\"en_name\":\"Renamed\"}").exchange())
                .expectNextMatches(event -> is(event, "UPDATE", "Franchise") && "Renamed".equals(event.data().get("name").asText()))
                .then(() -> client.delete().uri(tree[0].franchiseUri()).exchange())
                .expectNextMatches(event -> is(event, "DELETE", "Franchise"))
                .expectNextMatches(event -> is(event, "DELETE", "Branch"))
                .expectNextMatches(event -> is(event, "DELETE", "Product"))
                .then(() -> client.post().uri(tree[0].franchiseUri() + "/restore").exchange())
                .expectNextMatches(event -> is(event, "RESTORE", "Franchise"))
                .expectNextMatches(event -> is(event, "RESTORE", "Branch"))
                .expectNextMatches(event -> is(event, "RESTORE", "Product"))
                .thenCancel()
                .verify(TIMEOUT);
    }

    private static boolean is(ServerSentEvent<JsonNode> event,
            String action, String entityType) {
        return action.equals(event.event()) && event.data() != null && entityType.equals(event.data().get("entityType").asText());
    }

    @Test
    void eventsFromAnotherInstanceReachSseClientsThroughRedis() {
        EntityChangedEvent foreign = new EntityChangedEvent("foreign-1", Instant.parse("2026-03-10T12:00:00Z"),
                AuditAction.UPDATE, "Product", "p-x", "f-foreign", "b-x", "Hamburguesa", "Burger", 7);

        StepVerifier.create(SseSubscription.open(port, "/api/v1/en/franchises/f-foreign/events"))
                .expectNextMatches(SseSubscription::isHeartbeat)
                .then(() -> redis.convertAndSend(ChangeEventStream.CHANNEL, json.writeValueAsString(foreign)).block(TIMEOUT))
                .assertNext(event -> {
                    assertThat(event.id()).isEqualTo("foreign-1");
                    assertThat(event.data().get("name").asText()).isEqualTo("Burger");
                    assertThat(event.data().get("stock").asInt()).isEqualTo(7);
                })
                .thenCancel()
                .verify(TIMEOUT);
    }
}
