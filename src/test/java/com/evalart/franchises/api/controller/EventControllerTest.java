package com.evalart.franchises.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.evalart.franchises.api.dto.ChangeEventResponse;
import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.config.AdminProperties;
import com.evalart.franchises.config.EventsProperties;
import com.evalart.franchises.event.ChangeEventStream;
import com.evalart.franchises.event.EntityChangedEvent;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

@WebFluxTest(EventController.class)
@EnableConfigurationProperties({EventsProperties.class, AdminProperties.class})
class EventControllerTest {

    private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");
    private static final ParameterizedTypeReference<ServerSentEvent<ChangeEventResponse>> SSE = new ParameterizedTypeReference<>() {
    };

    @Autowired WebTestClient client;
    @MockitoBean ChangeEventStream stream;

    private static EntityChangedEvent stockChange(String eventId, String franchiseId, String enName, int stock) {
        return new EntityChangedEvent(eventId, NOW, AuditAction.UPDATE, "Product", "p1", franchiseId, "b1",
                "Hamburguesa Clásica", enName, stock);
    }

    private Flux<ServerSentEvent<ChangeEventResponse>> open(String uri) {
        return client.mutate().responseTimeout(Duration.ofSeconds(5)).build()
                .get().uri(uri).accept(MediaType.TEXT_EVENT_STREAM)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)
                .returnResult(SSE)
                .getResponseBody();
    }

    private Flux<ServerSentEvent<ChangeEventResponse>> openChanges(String uri) {
        return open(uri).filter(event -> event.data() != null);
    }

    @Test
    void heartbeatCommentIsSentImmediatelyWhenNothingHappens() {
        when(stream.events()).thenReturn(Flux.never());

        StepVerifier.create(open("/api/v1/en/events").take(1))
                .assertNext(heartbeat -> {
                    assertThat(heartbeat.comment()).isEqualTo("heartbeat");
                    assertThat(heartbeat.data()).isNull();
                })
                .verifyComplete();
    }

    @Test
    void englishRouteSendsEventsWithIdActionAndResolvedName() {
        when(stream.events()).thenReturn(Flux.just(stockChange("e1", "f1", "Classic Burger", 25)));

        StepVerifier.create(openChanges("/api/v1/en/events").take(1))
                .assertNext(event -> {
                    assertThat(event.id()).isEqualTo("e1");
                    assertThat(event.event()).isEqualTo("UPDATE");
                    ChangeEventResponse data = event.data();
                    assertThat(data.name()).isEqualTo("Classic Burger");
                    assertThat(data.esName()).isEqualTo("Hamburguesa Clásica");
                    assertThat(data.enName()).isEqualTo("Classic Burger");
                    assertThat(data.stock()).isEqualTo(25);
                    assertThat(data.entityType()).isEqualTo("Product");
                    assertThat(data.franchiseId()).isEqualTo("f1");
                    assertThat(data.branchId()).isEqualTo("b1");
                    assertThat(data.occurredAt()).isEqualTo(NOW);
                })
                .verifyComplete();
    }

    @Test
    void spanishRouteResolvesSpanishNameAndFallsBackWhenEnglishIsMissing() {
        when(stream.events()).thenReturn(Flux.just(stockChange("e1", "f1", "Classic Burger", 25), stockChange("e2", "f1", null, 3)));

        StepVerifier.create(openChanges("/api/v1/es/eventos").take(2))
                .assertNext(event -> assertThat(event.data().name()).isEqualTo("Hamburguesa Clásica"))
                .assertNext(event -> assertThat(event.data().name()).isEqualTo("Hamburguesa Clásica"))
                .verifyComplete();
    }

    @Test
    void englishNameFallsBackToSpanishWhenMissing() {
        when(stream.events()).thenReturn(Flux.just(stockChange("e2", "f1", null, 3)));

        StepVerifier.create(openChanges("/api/v1/en/events").take(1))
                .assertNext(event -> assertThat(event.data().name()).isEqualTo("Hamburguesa Clásica"))
                .verifyComplete();
    }

    @Test
    void franchiseRoutesSubscribeToTheFilteredStreamOnBothLanguages() {
        when(stream.eventsOfFranchise("f1")).thenReturn(Flux.just(stockChange("e1", "f1", "Classic Burger", 9)));

        StepVerifier.create(openChanges("/api/v1/en/franchises/f1/events").take(1))
                .assertNext(event -> assertThat(event.data().stock()).isEqualTo(9))
                .verifyComplete();
        StepVerifier.create(openChanges("/api/v1/es/franquicias/f1/eventos").take(1))
                .assertNext(event -> assertThat(event.data().name()).isEqualTo("Hamburguesa Clásica"))
                .verifyComplete();
    }

    @Test
    void mixedLanguageRoutesAreNotExposed() {
        client.get().uri("/api/v1/en/eventos").accept(MediaType.TEXT_EVENT_STREAM).exchange().expectStatus().isNotFound();
        client.get().uri("/api/v1/es/franquicias/f1/events").accept(MediaType.TEXT_EVENT_STREAM).exchange().expectStatus().isNotFound();
    }
}
