package com.challenge.customers.exception;

public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException() {
        super("A customer with the same email already exists");
    }
}
