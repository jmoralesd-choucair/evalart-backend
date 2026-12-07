package com.evalart.franchises.service;

import com.evalart.franchises.domain.exception.DuplicateNameException;
import com.evalart.franchises.i18n.TranslatedName;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import reactor.core.publisher.Mono;

final class NameRules {

    private NameRules() {
    }

    static Mono<Void> ensureAvailable(
            String entityType,
            Function<String, Mono<Boolean>> esNameTaken,
            Function<String, Mono<Boolean>> enNameTaken,
            TranslatedName candidate,
            TranslatedName current) {
        Mono<Void> esCheck = changed(candidate.esName(), current == null ? null : current.esName())
                ? failIfTaken(entityType, candidate.esName(), esNameTaken)
                : Mono.empty();
        Mono<Void> enCheck = candidate.enName() != null && changed(candidate.enName(), current == null ? null : current.enName())
                ? failIfTaken(entityType, candidate.enName(), enNameTaken)
                : Mono.empty();
        return esCheck.then(enCheck);
    }

    static Map<String, Object> created(TranslatedName names) {
        return namesChange(null, names);
    }

    static Map<String, Object> namesChange(TranslatedName from, TranslatedName to) {
        Map<String, Object> changes = new HashMap<>();
        addIfDifferent(changes, "es_name", from == null ? null : from.esName(), to.esName());
        addIfDifferent(changes, "en_name", from == null ? null : from.enName(), to.enName());
        return changes;
    }

    static Map<String, Object> deletedAt(Object from, Object to) {
        Map<String, Object> change = new HashMap<>();
        change.put("from", from);
        change.put("to", to);
        return Map.of("deletedAt", change);
    }

    private static void addIfDifferent(Map<String, Object> changes, String field, String from, String to) {
        if (from == null ? to != null : !from.equals(to)) {
            Map<String, Object> change = new HashMap<>();
            change.put("from", from);
            change.put("to", to);
            changes.put(field, change);
        }
    }

    private static boolean changed(String candidate, String current) {
        return current == null || !current.equalsIgnoreCase(candidate);
    }

    private static Mono<Void> failIfTaken(String entityType, String name, Function<String, Mono<Boolean>> taken) {
        return taken.apply(name)
                .filter(exists -> exists)
                .flatMap(exists -> Mono.<Void>error(new DuplicateNameException(entityType, name)));
    }
}
