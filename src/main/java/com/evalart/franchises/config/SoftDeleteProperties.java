package com.evalart.franchises.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.soft-delete")
public record SoftDeleteProperties(@DefaultValue("30d") Duration retention) {
}
