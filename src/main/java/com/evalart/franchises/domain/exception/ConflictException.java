package com.evalart.franchises.domain.exception;

public class ConflictException extends DomainException {

    private ConflictException(String code, String defaultMessage, Object... arguments) {
        super(code, defaultMessage, arguments);
    }

    public static ConflictException notDeleted(String entityType, String id) {
        return new ConflictException("error.not-deleted", "%s '%s' is not deleted".formatted(entityType, id), entity(entityType), id);
    }
}
