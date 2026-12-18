package com.library.common;

import org.springframework.http.HttpStatus;

/**
 * Business error catalogue from docs/API.md §1.4.
 */
public enum ErrorCode {

    INVALID_PARAMETER(40001, HttpStatus.BAD_REQUEST, "Invalid parameter"),
    BUSINESS_RULE_VIOLATION(40002, HttpStatus.BAD_REQUEST, "Business rule violated"),
    UNAUTHORIZED(40100, HttpStatus.UNAUTHORIZED, "Unauthorized"),
    BAD_CREDENTIALS(40101, HttpStatus.UNAUTHORIZED, "Bad credentials"),
    FORBIDDEN(40300, HttpStatus.FORBIDDEN, "Forbidden"),
    NOT_FOUND(40400, HttpStatus.NOT_FOUND, "Not found"),
    METHOD_NOT_ALLOWED(40500, HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
    NOT_ACCEPTABLE(40600, HttpStatus.NOT_ACCEPTABLE, "Not acceptable"),
    CONFLICT(40900, HttpStatus.CONFLICT, "Conflict"),
    UNSUPPORTED_MEDIA_TYPE(41500, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type"),
    UNPROCESSABLE(42200, HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable entity"),
    TOO_MANY_REQUESTS(42900, HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
    INTERNAL_ERROR(50000, HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");

    private final int code;
    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus status, String defaultMessage) {
        this.code = code;
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public int getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
