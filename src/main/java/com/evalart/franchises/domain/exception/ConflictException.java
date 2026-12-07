package com.evalart.franchises.domain.exception;

public class ConflictException extends DomainException {

    private ConflictException(String code, String defaultMessage, Object... arguments) {
        super(code, defaultMessage, arguments);
    }

    public static ConflictException parentDeleted(String entityType, String parentType, String parentId) {
        return new ConflictException("error.parent-deleted",
                "%s '%s' is deleted; restore it first".formatted(parentType, parentId), entity(entityType), entity(parentType), parentId);
    }

    public static ConflictException notDeleted(String entityType, String id) {
        return new ConflictException("error.not-deleted", "%s '%s' is not deleted".formatted(entityType, id), entity(entityType), id);
    }
}
