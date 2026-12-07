package com.evalart.franchises.i18n;

import java.util.Locale;

public enum Language {
    ES("es"),
    EN("en");

    public static final Language FALLBACK = ES;

    private final String code;

    Language(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public Locale locale() {
        return Locale.forLanguageTag(code);
    }

    public static Language fromCode(String code) {
        for (Language language : values()) {
            if (language.code.equalsIgnoreCase(code)) {
                return language;
            }
        }
        return FALLBACK;
    }
}
