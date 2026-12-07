package com.evalart.franchises.domain.model;

import com.evalart.franchises.i18n.Translatable;
import com.evalart.franchises.i18n.TranslatedName;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "products")
public record Product(
        @Id String id,
        String franchiseId,
        String branchId,
        @Field("es_name") String esName,
        @Field("en_name") String enName,
        int stock,
        @Version Long version,
        Instant createdAt,
        Instant updatedAt,
        Instant deletedAt) implements SoftDeletable, Translatable {

    public static Product create(String franchiseId, String branchId, TranslatedName name, int stock, Instant now) {
        return new Product(null, franchiseId, branchId, name.esName(), name.enName(), stock, null, now, now, null);
    }

    public Product renamed(TranslatedName newName, Instant now) {
        return new Product(id, franchiseId, branchId, newName.esName(), newName.enName(), stock, version, createdAt, now, deletedAt);
    }

    public Product deletedAt(Instant timestamp) {
        return new Product(id, franchiseId, branchId, esName, enName, stock, version, createdAt, updatedAt, timestamp);
    }

    public Product restored(Instant now) {
        return new Product(id, franchiseId, branchId, esName, enName, stock, version, createdAt, now, null);
    }
}
