package com.evalart.franchises.domain.model;

import com.evalart.franchises.i18n.Translatable;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "franchises")
public record Franchise(
        @Id String id,
        @Field("es_name") String esName,
        @Field("en_name") String enName,
        Instant createdAt,
        Instant updatedAt,
        Instant deletedAt) implements SoftDeletable, Translatable {

    public static Franchise create(TranslatedName name, Instant now) {
        return new Franchise(null, name.esName(), name.enName(), now, now, null);
    }

    public Franchise renamed(TranslatedName newName, Instant now) {
        return new Franchise(id, newName.esName(), newName.enName(), createdAt, now, deletedAt);
    }

    public Franchise deletedAt(Instant timestamp) {
        return new Franchise(id, esName, enName, createdAt, updatedAt, timestamp);
    }

    public Franchise restored(Instant now) {
        return new Franchise(id, esName, enName, createdAt, now, null);
    }
}
