package com.evalart.franchises.api.controller;

import static com.evalart.franchises.api.controller.Routes.*;

import com.evalart.franchises.api.dto.ChangeEventResponse;
import com.evalart.franchises.api.mapper.ChangeEventMapper;
import com.evalart.franchises.config.EventsProperties;
import com.evalart.franchises.event.ChangeEventStream;
import com.evalart.franchises.event.EntityChangedEvent;
import com.evalart.franchises.i18n.Language;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@Tag(name = "Events", description = "Realtime change notifications over Server-Sent Events")
public class EventController {

    private static final String FRANCHISE_ID_EXAMPLE = "665f1c2e8b3a4d0012a1b2c3";
    private static final String HEARTBEAT_COMMENT = "heartbeat";

    private final ChangeEventStream stream;
    private final EventsProperties properties;

    public EventController(ChangeEventStream stream, EventsProperties properties) {
        this.stream = stream;
        this.properties = properties;
    }

    @GetMapping(path = {EVENTS_ES, EVENTS_EN}, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream every change",
            description = """
                    Opens a Server-Sent Events stream with every create, update, delete, restore and stock change \
                    of any franchise, branch or product. The SSE `event` is the action, the `id` is the event id and the \
                    data is a ChangeEventResponse whose `name` is resolved in the route language. A comment line is sent \
                    every 15 seconds to keep proxies from closing the connection.

                    Try it: `curl -N -H 'Accept: text/event-stream' http://localhost:8080/api/v1/en/events`""")
    @ApiResponse(responseCode = "200", description = "Endless event stream",
            content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                    schema = @Schema(implementation = ChangeEventResponse.class)))
    public Flux<ServerSentEvent<ChangeEventResponse>> all(@Parameter(hidden = true) Language language) {
        return withHeartbeat(stream.events(), language);
    }

    @GetMapping(path = {FRANCHISE_EVENTS_ES, FRANCHISE_EVENTS_EN}, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream the changes of one franchise",
            description = """
                    Same stream as the global one, limited to the given franchise and everything under it \
                    (its branches and products). Stock changes arrive with the new `stock` value.

                    Try it: `curl -N -H 'Accept: text/event-stream' http://localhost:8080/api/v1/en/franchises/{franchiseId}/events`""")
    @ApiResponse(responseCode = "200", description = "Endless event stream",
            content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                    schema = @Schema(implementation = ChangeEventResponse.class)))
    public Flux<ServerSentEvent<ChangeEventResponse>> ofFranchise(
            @Parameter(description = "Franchise identifier", example = FRANCHISE_ID_EXAMPLE) @PathVariable String franchiseId,
            @Parameter(hidden = true) Language language) {
        return withHeartbeat(stream.eventsOfFranchise(franchiseId), language);
    }

    // The immediate first comment flushes the response headers so clients know the subscription is live.
    private Flux<ServerSentEvent<ChangeEventResponse>> withHeartbeat(Flux<EntityChangedEvent> events, Language language) {
        Flux<ServerSentEvent<ChangeEventResponse>> changes = events.map(event -> ChangeEventMapper.toServerSentEvent(event, language));
        Flux<ServerSentEvent<ChangeEventResponse>> heartbeat = Flux.interval(Duration.ZERO, properties.heartbeat())
                .map(tick -> ServerSentEvent.<ChangeEventResponse>builder().comment(HEARTBEAT_COMMENT).build());
        return Flux.merge(changes, heartbeat);
    }
}
