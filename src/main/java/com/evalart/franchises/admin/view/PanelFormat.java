package com.evalart.franchises.admin.view;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

@Component("panelFormat")
public class PanelFormat {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    public String timestamp(Instant instant) {
        return instant == null ? "" : TIMESTAMP.format(instant);
    }
}
