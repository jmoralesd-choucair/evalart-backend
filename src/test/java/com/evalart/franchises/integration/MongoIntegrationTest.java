package com.evalart.franchises.integration;

import com.evalart.franchises.audit.AuditLog;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.cache.enabled=false", "app.events.redis-enabled=false"})
@Testcontainers(disabledWithoutDocker = true)
abstract class MongoIntegrationTest {

    // One container for the whole JVM: the Spring context is cached across test classes and must keep a live Mongo.
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:8");

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        if (!MONGO.isRunning()) {
            MONGO.start();
        }
        registry.add("spring.mongodb.uri", () -> MONGO.getReplicaSetUrl("franchises"));
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    ReactiveMongoTemplate mongo;

    WebTestClient client;

    @BeforeEach
    void resetDatabase() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).responseTimeout(Duration.ofSeconds(30)).build();
        mongo.remove(new Query(), Franchise.class)
                .then(mongo.remove(new Query(), Branch.class))
                .then(mongo.remove(new Query(), Product.class))
                .then(mongo.remove(new Query(), AuditLog.class))
                .block();
    }
}
