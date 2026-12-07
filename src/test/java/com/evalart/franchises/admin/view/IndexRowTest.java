package com.evalart.franchises.admin.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class IndexRowTest {

    @Test
    void ttlUsesTheLargestExactUnit() {
        assertThat(IndexRow.Ttl.of(Duration.ofDays(30))).isEqualTo(new IndexRow.Ttl(30, "days"));
        assertThat(IndexRow.Ttl.of(Duration.ofHours(36))).isEqualTo(new IndexRow.Ttl(36, "hours"));
        assertThat(IndexRow.Ttl.of(Duration.ofMinutes(90))).isEqualTo(new IndexRow.Ttl(90, "minutes"));
        assertThat(IndexRow.Ttl.of(Duration.ofSeconds(45))).isEqualTo(new IndexRow.Ttl(45, "seconds"));
        assertThat(IndexRow.Ttl.of(Duration.ofSeconds(61))).isEqualTo(new IndexRow.Ttl(61, "seconds"));
    }
}
