package com.evalart.franchises.admin.view;

import static org.assertj.core.api.Assertions.assertThat;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLog;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditRowMapperTest {

    private final AuditRowMapper mapper = new AuditRowMapper(new PanelFormat());

    @Test
    void rendersFromToTransitionsWithEmptyMarkerForNulls() {
        Map<String, Object> enName = new HashMap<>();
        enName.put("from", null);
        enName.put("to", "El Corral Burgers");
        AuditLog log = new AuditLog("1", Instant.parse("2026-03-10T12:00:05Z"), "maria", AuditAction.UPDATE,
                "Franchise", "f1", "Hamburguesas El Corral", Map.of("en_name", enName));

        AuditRow row = mapper.toRow(log);

        assertThat(row.timestamp()).isEqualTo("2026-03-10 12:00:05");
        assertThat(row.actionStyle()).isEqualTo("update");
        assertThat(row.changes()).singleElement().satisfies(change -> {
            assertThat(change.field()).isEqualTo("en_name");
            assertThat(change.transition()).isTrue();
            assertThat(change.from()).isEqualTo("—");
            assertThat(change.to()).isEqualTo("El Corral Burgers");
        });
    }

    @Test
    void rendersFlatValuesAsSnapshotsAndStyleForUnderscoredActions() {
        AuditLog log = new AuditLog("2", Instant.parse("2026-03-10T12:00:00Z"), "api", AuditAction.STOCK_REJECTED,
                "Product", "p1", "Papas", Map.of("requested", -20, "available", 15));

        AuditRow row = mapper.toRow(log);

        assertThat(row.actionStyle()).isEqualTo("stock-rejected");
        assertThat(row.changes()).extracting(AuditRow.ChangeLine::field).containsExactly("available", "requested");
        assertThat(row.changes()).allSatisfy(change -> assertThat(change.transition()).isFalse());
        assertThat(row.changes()).extracting(AuditRow.ChangeLine::to).containsExactly("15", "-20");
    }

    @Test
    void toleratesEntriesWithoutChanges() {
        AuditLog log = new AuditLog("3", Instant.parse("2026-03-10T12:00:00Z"), "api", AuditAction.PURGE,
                "Product", "p1", "Papas", null);

        assertThat(mapper.toRow(log).changes()).isEmpty();
    }
}
