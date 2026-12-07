package com.evalart.franchises.integration;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

abstract class RedisIntegrationTest extends MongoIntegrationTest {

    static final int REDIS_PORT = 6379;

    // Same singleton approach as Mongo: the cached Spring context outlives each test class.
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8").withExposedPorts(REDIS_PORT);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        if (!REDIS.isRunning()) {
            REDIS.start();
        }
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(REDIS_PORT));
        registry.add("app.cache.enabled", () -> "true");
        registry.add("app.events.redis-enabled", () -> "true");
    }
}
