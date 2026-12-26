package com.challenge.customers.exception;

public class InvalidCountryException extends RuntimeException {

    public InvalidCountryException(String countryCode) {
        super("Country code does not exist in the external provider: " + countryCode);
    }
}
