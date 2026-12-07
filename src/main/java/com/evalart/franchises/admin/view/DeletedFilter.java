package com.evalart.franchises.admin.view;

import java.util.Locale;

public enum DeletedFilter {

    ACTIVE, ALL, DELETED;

    public static DeletedFilter fromParam(String value) {
        if (value == null) {
            return ALL;
        }
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return ALL;
        }
    }
}
