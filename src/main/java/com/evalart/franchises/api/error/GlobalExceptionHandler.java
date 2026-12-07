package com.evalart.franchises.api.error;

import com.evalart.franchises.domain.exception.DomainException;
import com.evalart.franchises.domain.exception.ResourceNotFoundException;
import com.evalart.franchises.i18n.RequestLanguage;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final MessageSource messages;

    public GlobalExceptionHandler(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException exception, ServerWebExchange exchange) {
        return domainProblem(HttpStatus.NOT_FOUND, "problem.not-found", exception, exchange);
    }

    @ExceptionHandler(DomainException.class)
    public ProblemDetail handleConflict(DomainException exception, ServerWebExchange exchange) {
        return domainProblem(HttpStatus.CONFLICT, "problem.conflict", exception, exchange);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException exception, ServerWebExchange exchange) {
        Locale locale = localeOf(exchange);
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "problem.conflict", locale);
        problem.setDetail(messages.getMessage("error.concurrent-modification", null, locale));
        return problem;
    }

    @ExceptionHandler(WebExchangeBindException.class)
    public ProblemDetail handleValidation(WebExchangeBindException exception, ServerWebExchange exchange) {
        Locale locale = localeOf(exchange);
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getFieldErrors().forEach(error -> errors.putIfAbsent(
                jsonName(error.getField()),
                messages.getMessage(String.valueOf(error.getDefaultMessage()), null, String.valueOf(error.getDefaultMessage()), locale)));
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "problem.validation", locale);
        problem.setDetail(messages.getMessage("problem.validation.detail", null, locale));
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ProblemDetail handleMalformedInput(ServerWebInputException exception, ServerWebExchange exchange) {
        Locale locale = localeOf(exchange);
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "problem.malformed", locale);
        problem.setDetail(messages.getMessage("problem.malformed.detail", null, locale));
        return problem;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail handleResponseStatus(ResponseStatusException exception) {
        return exception.getBody();
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception, ServerWebExchange exchange) {
        log.error("Unexpected error on {}", exchange.getRequest().getPath(), exception);
        Locale locale = localeOf(exchange);
        ProblemDetail problem = problem(HttpStatus.INTERNAL_SERVER_ERROR, "problem.internal", locale);
        problem.setDetail(messages.getMessage("problem.internal.detail", null, locale));
        return problem;
    }

    private ProblemDetail domainProblem(HttpStatus status, String titleKey, DomainException exception, ServerWebExchange exchange) {
        Locale locale = localeOf(exchange);
        ProblemDetail problem = problem(status, titleKey, locale);
        problem.setDetail(messages.getMessage(exception, locale));
        exception.properties().forEach(problem::setProperty);
        return problem;
    }

    private ProblemDetail problem(HttpStatus status, String titleKey, Locale locale) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(messages.getMessage(titleKey, null, locale));
        return problem;
    }

    private Locale localeOf(ServerWebExchange exchange) {
        return RequestLanguage.of(exchange).locale();
    }

    private String jsonName(String field) {
        return switch (field) {
            case "esName" -> "es_name";
            case "enName" -> "en_name";
            case "deltaNonZero" -> "delta";
            default -> field;
        };
    }
}
