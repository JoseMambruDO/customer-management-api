package com.challenge.customers.dto.request;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CustomerUpdateValidator implements ConstraintValidator<ValidCustomerUpdate, CustomerUpdateRequest> {

    @Override
    public boolean isValid(CustomerUpdateRequest request, ConstraintValidatorContext context) {
        if (request == null) {
            return true;
        }
        if (!request.hasAnyField()) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "at least one of email, address, phone or country must be provided").addConstraintViolation();
            return false;
        }

        boolean valid = true;
        valid &= requireValueWhenPresent(request.hasEmail(), request.getEmail(), "email", context);
        valid &= requireValueWhenPresent(request.hasAddress(), request.getAddress(), "address", context);
        valid &= requireValueWhenPresent(request.hasPhone(), request.getPhone(), "phone", context);
        valid &= requireValueWhenPresent(request.hasCountry(), request.getCountry(), "country", context);
        return valid;
    }

    private boolean requireValueWhenPresent(boolean present, String value, String field, ConstraintValidatorContext context) {
        if (present && value == null) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate("must not be null or blank when provided")
                    .addPropertyNode(field)
                    .addConstraintViolation();
            return false;
        }
        return true;
    }
}
