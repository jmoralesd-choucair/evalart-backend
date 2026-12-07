package com.evalart.franchises.domain.exception;

public class ResourceNotFoundException extends DomainException {

    public ResourceNotFoundException(String entityType, String id) {
        super("error.not-found", "%s with id '%s' was not found".formatted(entityType, id), entity(entityType), id);
    }
}
