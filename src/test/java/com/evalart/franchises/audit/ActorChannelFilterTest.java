package com.evalart.franchises.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ActorChannelFilterTest {

    private final ActorChannelFilter filter = new ActorChannelFilter();

    private ActorChannel channelSeenDownstream(String path) {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path));
        var seen = new AtomicReference<ActorChannel>();
        StepVerifier.create(filter.filter(exchange, ignored -> Mono.deferContextual(context -> {
            seen.set(context.get(ActorChannel.CONTEXT_KEY));
            return Mono.empty();
        }))).verifyComplete();
        return seen.get();
    }

    @Test
    void panelPathsAreTaggedAsPanel() {
        assertThat(channelSeenDownstream("/admin")).isEqualTo(ActorChannel.PANEL);
        assertThat(channelSeenDownstream("/admin/franchises")).isEqualTo(ActorChannel.PANEL);
    }

    @Test
    void everythingElseIsTaggedAsApi() {
        assertThat(channelSeenDownstream("/api/v1/es/franquicias")).isEqualTo(ActorChannel.API);
        assertThat(channelSeenDownstream("/administrator")).isEqualTo(ActorChannel.API);
    }
}
