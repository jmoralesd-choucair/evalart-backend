package com.evalart.franchises.domain.exception;

public class DuplicateNameException extends DomainException {

    public DuplicateNameException(String entityType, String name) {
        super("error.duplicate-name", "%s with name '%s' already exists".formatted(entityType, name), entity(entityType), name);
    }
}
