package com.evalart.franchises.domain.model;

import com.evalart.franchises.i18n.Translatable;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "branches")
public record Branch(
        @Id String id,
        String franchiseId,
        @Field("es_name") String esName,
        @Field("en_name") String enName,
        Instant createdAt,
        Instant updatedAt,
        Instant deletedAt) implements SoftDeletable, Translatable {

    public static Branch create(String franchiseId, TranslatedName name, Instant now) {
        return new Branch(null, franchiseId, name.esName(), name.enName(), now, now, null);
    }

    public Branch renamed(TranslatedName newName, Instant now) {
        return new Branch(id, franchiseId, newName.esName(), newName.enName(), createdAt, now, deletedAt);
    }

    public Branch deletedAt(Instant timestamp) {
        return new Branch(id, franchiseId, esName, enName, createdAt, updatedAt, timestamp);
    }

    public Branch restored(Instant now) {
        return new Branch(id, franchiseId, esName, enName, createdAt, now, null);
    }
}
