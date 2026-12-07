package com.evalart.franchises.admin.view;

import com.evalart.franchises.admin.view.AuditRow.ChangeLine;
import com.evalart.franchises.audit.AuditLog;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

@Component
public class AuditRowMapper {

    private static final String EMPTY = "—";

    private final PanelFormat format;

    public AuditRowMapper(PanelFormat format) {
        this.format = format;
    }

    public AuditRow toRow(AuditLog log) {
        return new AuditRow(
                format.timestamp(log.timestamp()),
                log.actor(),
                log.action().name(),
                log.action().name().toLowerCase().replace('_', '-'),
                log.entityType(),
                log.entityId(),
                log.entityName(),
                changeLines(log.changes()));
    }

    private List<ChangeLine> changeLines(Map<String, Object> changes) {
        List<ChangeLine> lines = new ArrayList<>();
        if (changes != null) {
            new TreeMap<>(changes).forEach((field, value) -> lines.add(toLine(field, value)));
        }
        return lines;
    }

    private ChangeLine toLine(String field, Object value) {
        if (value instanceof Map<?, ?> map && (map.containsKey("from") || map.containsKey("to"))) {
            return new ChangeLine(field, display(map.get("from")), display(map.get("to")), true);
        }
        return new ChangeLine(field, null, display(value), false);
    }

    private String display(Object value) {
        return value == null ? EMPTY : String.valueOf(value);
    }
}
