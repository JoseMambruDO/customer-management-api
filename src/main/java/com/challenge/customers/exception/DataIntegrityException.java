package com.challenge.customers.exception;

public class DataIntegrityException extends RuntimeException {

    public DataIntegrityException(Throwable cause) {
        super("Database integrity constraint violated", cause);
    }
}
