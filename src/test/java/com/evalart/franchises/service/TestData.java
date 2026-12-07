package com.evalart.franchises.service;

import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

final class TestData {

    static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    static final Instant EARLIER = Instant.parse("2026-01-01T00:00:00Z");

    private TestData() {
    }

    static Franchise franchise(String id, String esName, String enName) {
        return new Franchise(id, esName, enName, EARLIER, EARLIER, null);
    }

    static Branch branch(String id, String franchiseId, String esName) {
        return new Branch(id, franchiseId, esName, null, EARLIER, EARLIER, null);
    }

    static Product product(String id, String branchId, String esName, int stock) {
        return new Product(id, "f1", branchId, esName, null, stock, 0L, EARLIER, EARLIER, null);
    }
}
