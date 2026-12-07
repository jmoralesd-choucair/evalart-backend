package com.evalart.franchises.api.controller;

final class ExpectedVersion {

    private static final long NEVER_MATCHES = -1L;

    private ExpectedVersion() {
    }

    static Long parse(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        String value = ifMatch.trim().replaceFirst("^W/", "").replace("\"", "");
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException notAVersion) {
            return NEVER_MATCHES;
        }
    }
}
