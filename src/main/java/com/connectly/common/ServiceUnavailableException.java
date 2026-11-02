package com.connectly.common;

import org.springframework.http.HttpStatus;

/** An external service (geocoding, image storage) failed; the client can retry later. */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
