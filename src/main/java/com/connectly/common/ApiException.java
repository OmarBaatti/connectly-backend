package com.connectly.common;

import org.springframework.http.HttpStatus;

/** A business error that maps to an HTTP status. Subclasses only fix the status. */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    protected ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
