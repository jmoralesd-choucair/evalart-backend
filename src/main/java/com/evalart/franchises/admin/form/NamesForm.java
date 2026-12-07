package com.evalart.franchises.admin.form;

import com.evalart.franchises.i18n.Translatable;
import com.evalart.franchises.i18n.TranslatedName;

public record NamesForm(String esName, String enName) {

    private static final int MAX_LENGTH = 100;

    public static NamesForm empty() {
        return new NamesForm("", "");
    }

    public static NamesForm of(Translatable entity) {
        return new NamesForm(entity.esName(), entity.enName() == null ? "" : entity.enName());
    }

    public TranslatedName toNames() {
        TranslatedName names = TranslatedName.of(esName, enName);
        if (names.esName() == null) {
            throw new InvalidFormException("admin.error.es-name-required");
        }
        if (names.esName().length() > MAX_LENGTH || (names.enName() != null && names.enName().length() > MAX_LENGTH)) {
            throw new InvalidFormException("admin.error.name-too-long", MAX_LENGTH);
        }
        return names;
    }
}
