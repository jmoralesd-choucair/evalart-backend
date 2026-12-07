package com.evalart.franchises.domain.exception;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.context.support.DefaultMessageSourceResolvable;

public abstract class DomainException extends RuntimeException implements MessageSourceResolvable {

    private final String code;
    private final transient Object[] arguments;

    protected DomainException(String code, String defaultMessage, Object... arguments) {
        super(defaultMessage);
        this.code = code;
        this.arguments = arguments;
    }

    @Override
    public String[] getCodes() {
        return new String[] {code};
    }

    @Override
    public Object[] getArguments() {
        return arguments;
    }

    @Override
    public String getDefaultMessage() {
        return getMessage();
    }

    public java.util.Map<String, Object> properties() {
        return java.util.Map.of();
    }

    protected static MessageSourceResolvable entity(String entityType) {
        return new DefaultMessageSourceResolvable(new String[] {"entity." + entityType}, entityType);
    }
}
