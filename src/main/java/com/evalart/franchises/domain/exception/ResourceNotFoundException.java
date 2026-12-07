package com.evalart.franchises.domain.exception;

public class ResourceNotFoundException extends DomainException {

    public ResourceNotFoundException(String resource, String id) {
        super("%s with id '%s' was not found".formatted(resource, id));
    }
}
