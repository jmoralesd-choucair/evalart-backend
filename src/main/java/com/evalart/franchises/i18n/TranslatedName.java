package com.evalart.franchises.i18n;

public record TranslatedName(String esName, String enName) {

    public static TranslatedName of(String esName, String enName) {
        return new TranslatedName(trimToNull(esName), trimToNull(enName));
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
