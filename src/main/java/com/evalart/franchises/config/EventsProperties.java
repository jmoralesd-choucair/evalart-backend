package com.evalart.franchises.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.events")
public record EventsProperties(
        @DefaultValue("true") boolean redisEnabled,
        @DefaultValue("15s") Duration heartbeat,
        @DefaultValue("1s") Duration publishTimeout) {
}
