package com.challenge.customers.exception;

/**
 * Raised when a POST or PATCH request arrives without a JSON request body.
 */
public class RequestBodyMissingException extends RuntimeException {

    public RequestBodyMissingException() {
        super("Request body is required");
    }
}
