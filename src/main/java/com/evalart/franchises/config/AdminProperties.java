package com.evalart.franchises.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(
        @DefaultValue("admin") String username,
        @DefaultValue("admin12345") String password,
        @DefaultValue("false") boolean authEnabled,
        @DefaultValue Tools tools) {

    public record Tools(@DefaultValue("") String mongoExpressUrl, @DefaultValue("") String redisinsightUrl) {

        public boolean any() {
            return !mongoExpressUrl.isBlank() || !redisinsightUrl.isBlank();
        }
    }
}
