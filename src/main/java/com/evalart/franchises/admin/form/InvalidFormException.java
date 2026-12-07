package com.evalart.franchises.admin.form;

import com.evalart.franchises.domain.exception.DomainException;

public class InvalidFormException extends DomainException {

    public InvalidFormException(String code, Object... arguments) {
        super(code, "Invalid form: " + code, arguments);
    }
}
