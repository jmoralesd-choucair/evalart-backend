package com.evalart.franchises.admin.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class PanelFormatTest {

    private final PanelFormat format = new PanelFormat();

    @Test
    void bytesAreScaledToTheNearestUnit() {
        assertThat(format.bytes(512)).isEqualTo("512 B");
        assertThat(format.bytes(1536)).isEqualTo("1.5 KB");
        assertThat(format.bytes(5L * 1024 * 1024)).isEqualTo("5.0 MB");
    }

    @Test
    void remainingTimeIsCompact() {
        assertThat(format.remaining(Duration.ofSeconds(42))).isEqualTo("42s");
        assertThat(format.remaining(Duration.ofSeconds(592))).isEqualTo("9m 52s");
        assertThat(format.remaining(Duration.ofSeconds(7500))).isEqualTo("2h 5m");
    }

    @Test
    void ratioIsShownAsPercentage() {
        assertThat(format.percent(0.5)).isEqualTo("50.0%");
        assertThat(format.percent(0)).isEqualTo("0.0%");
    }
}
