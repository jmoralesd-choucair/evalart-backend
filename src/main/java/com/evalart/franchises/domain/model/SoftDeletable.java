package com.evalart.franchises.domain.model;

import com.evalart.franchises.i18n.Translatable;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Instant;

public interface SoftDeletable {

    Instant deletedAt();

    default boolean isDeleted() {
        return deletedAt() != null;
    }
}
