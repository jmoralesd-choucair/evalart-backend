package com.evalart.franchises.api.mapper;

import com.evalart.franchises.api.dto.ChangeEventResponse;
import com.evalart.franchises.event.EntityChangedEvent;
import com.evalart.franchises.i18n.Language;
import org.springframework.http.codec.ServerSentEvent;

public final class ChangeEventMapper {

    private ChangeEventMapper() {
    }

    public static ServerSentEvent<ChangeEventResponse> toServerSentEvent(EntityChangedEvent event, Language language) {
        ChangeEventResponse data = new ChangeEventResponse(event.eventId(), event.occurredAt(), event.action().name(),
                event.entityType(), event.entityId(), event.franchiseId(), event.branchId(), event.nameIn(language),
                event.esName(), event.enName(), event.stock());
        return ServerSentEvent.<ChangeEventResponse>builder()
                .id(event.eventId())
                .event(event.action().name())
                .data(data)
                .build();
    }
}
