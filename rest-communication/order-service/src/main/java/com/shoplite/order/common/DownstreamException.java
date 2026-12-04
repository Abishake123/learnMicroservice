package com.shoplite.order.common;

import org.springframework.http.HttpStatus;

/** A service we depend on failed. */
public class DownstreamException extends RuntimeException {

    private final HttpStatus status;

    public DownstreamException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
