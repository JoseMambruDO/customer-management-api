package com.challenge.customers.exception;

public class InvalidCountryFilterException extends RuntimeException {

    public InvalidCountryFilterException() {
        super("Query parameter 'country' must be a two-letter ISO 3166-1 alpha-2 code");
    }
}
