package com.evalart.franchises.i18n;

public interface Translatable {

    String esName();

    String enName();

    default String nameIn(Language language) {
        if (language == Language.EN && enName() != null && !enName().isBlank()) {
            return enName();
        }
        return esName();
    }

    default TranslatedName names() {
        return new TranslatedName(esName(), enName());
    }
}
