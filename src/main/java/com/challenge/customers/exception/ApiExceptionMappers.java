package com.challenge.customers.exception;

import com.challenge.customers.dto.response.ApiError;
import com.challenge.customers.dto.response.ValidationErrorDetail;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;

@ApplicationScoped
public class ApiExceptionMappers {

    private static final Logger LOG = Logger.getLogger(ApiExceptionMappers.class);

    @Context
    UriInfo uriInfo;

    @ServerExceptionMapper
    public Response handleCustomerNotFound(CustomerNotFoundException exception) {
        return error(404, "CUSTOMER_NOT_FOUND", "Customer not found", null);
    }

    @ServerExceptionMapper
    public Response handleDuplicateEmail(DuplicateEmailException exception) {
        return error(409, "EMAIL_ALREADY_EXISTS", "A customer with the same email already exists", null);
    }

    @ServerExceptionMapper
    public Response handleInvalidCountry(InvalidCountryException exception) {
        return error(422, "INVALID_COUNTRY", "Country code is not valid or does not exist", null);
    }

    @ServerExceptionMapper
    public Response handleCountryDemonymNotFound(CountryDemonymNotFoundException exception) {
        return error(422, "COUNTRY_DEMONYM_UNAVAILABLE",
                "No Spanish or English demonym is available for the specified country", null);
    }

    @ServerExceptionMapper
    public Response handleInvalidCountryFilter(InvalidCountryFilterException exception) {
        return error(400, "VALIDATION_ERROR", exception.getMessage(), null);
    }

    @ServerExceptionMapper
    public Response handleProviderFailure(CountryProviderException exception) {
        LOG.warnf("Countries API request failed: type=%s status=%s country=%s",
                exception.getFailureType(), exception.getHttpStatus(), exception.getCountryCode());
        return error(503, "COUNTRY_PROVIDER_UNAVAILABLE",
                "The country provider service is temporarily unavailable", null);
    }

    @ServerExceptionMapper
    public Response handleDataIntegrity(DataIntegrityException exception) {
        LOG.error("Database integrity constraint was violated", exception);
        return error(409, "DATA_INTEGRITY_ERROR", "The request conflicts with stored data integrity rules", null);
    }

    @ServerExceptionMapper
    public Response handleConstraintViolation(ConstraintViolationException exception) {
        List<ValidationErrorDetail> details = exception.getConstraintViolations().stream()
                .map(this::toDetail)
                .sorted(Comparator.comparing(ValidationErrorDetail::field).thenComparing(ValidationErrorDetail::message))
                .toList();
        return error(400, "VALIDATION_ERROR", "Request validation failed", details);
    }

    @ServerExceptionMapper
    public Response handleMismatchedInput(MismatchedInputException exception) {
        return error(400, "MALFORMED_REQUEST",
                "Request body does not match the expected schema or contains unsupported fields", null);
    }

    @ServerExceptionMapper
    public Response handleMalformedJson(JacksonException exception) {
        return error(400, "MALFORMED_REQUEST", "Malformed JSON request body", null);
    }

    @ServerExceptionMapper
    public Response handleMissingRequestBody(RequestBodyMissingException exception) {
        return error(400, "MALFORMED_REQUEST", "Request body is required", null);
    }

    @ServerExceptionMapper
    public Response handleWebApplicationException(WebApplicationException exception) {
        int status = exception.getResponse() == null ? 500 : exception.getResponse().getStatus();
        return switch (status) {
            case 400 -> hasJacksonCause(exception)
                    ? error(400, "MALFORMED_REQUEST", "Malformed JSON request body", null)
                    : error(400, "BAD_REQUEST", "Bad request", null);
            case 404 -> error(404, "NOT_FOUND", "Resource not found", null);
            case 405 -> error(405, "METHOD_NOT_ALLOWED", "HTTP method is not allowed for this resource", null);
            case 406 -> error(406, "NOT_ACCEPTABLE", "Requested media type is not acceptable", null);
            case 415 -> error(415, "UNSUPPORTED_MEDIA_TYPE", "Content type is not supported", null);
            default -> error(status, "HTTP_ERROR", "The request could not be processed", null);
        };
    }

    @ServerExceptionMapper
    public Response handleUnexpected(Exception exception) {
        LOG.error("Unexpected error while processing request", exception);
        return error(500, "INTERNAL_ERROR", "An unexpected error occurred", null);
    }

    private boolean hasJacksonCause(Throwable throwable) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause instanceof JacksonException) {
                return true;
            }
        }
        return false;
    }

    private ValidationErrorDetail toDetail(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath() == null ? "" : violation.getPropertyPath().toString();
        String field = path.isBlank() ? "request" : path.substring(path.lastIndexOf('.') + 1);
        return new ValidationErrorDetail(field, violation.getMessage());
    }

    private Response error(int status, String code, String message, List<ValidationErrorDetail> details) {
        ApiError body = new ApiError(Instant.now().toString(), status, code, message, requestPath(), details);
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(body)
                .build();
    }

    private String requestPath() {
        if (uriInfo == null || uriInfo.getRequestUri() == null) {
            return "/";
        }
        String path = uriInfo.getRequestUri().getPath();
        return path == null || path.isEmpty() ? "/" : path;
    }
}
