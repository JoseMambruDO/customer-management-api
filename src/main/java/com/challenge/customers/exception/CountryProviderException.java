package com.challenge.customers.exception;

public class CountryProviderException extends RuntimeException {

    public enum FailureType {
        AUTHENTICATION,
        ACCESS_RESTRICTED,
        RATE_LIMITED,
        SERVER_ERROR,
        TIMEOUT,
        COMMUNICATION_ERROR,
        INVALID_RESPONSE,
        UNEXPECTED_STATUS
    }

    private final FailureType failureType;
    private final String countryCode;
    private final Integer httpStatus;
    private final boolean transientFailure;

    public CountryProviderException(FailureType failureType, String countryCode, Integer httpStatus,
                                    boolean transientFailure, String message, Throwable cause) {
        super(message, cause);
        this.failureType = failureType;
        this.countryCode = countryCode;
        this.httpStatus = httpStatus;
        this.transientFailure = transientFailure;
    }

    public CountryProviderException(FailureType failureType, String countryCode, Integer httpStatus,
                                    boolean transientFailure, String message) {
        this(failureType, countryCode, httpStatus, transientFailure, message, null);
    }

    public FailureType getFailureType() {
        return failureType;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public boolean isTransient() {
        return transientFailure;
    }
}
