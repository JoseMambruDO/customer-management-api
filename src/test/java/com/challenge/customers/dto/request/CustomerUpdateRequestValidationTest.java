package com.challenge.customers.dto.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CustomerUpdateRequestValidationTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static void assertViolationOn(Set<ConstraintViolation<CustomerUpdateRequest>> violations, String field) {
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals(field)),
                () -> "Expected violation on " + field + " but got " + violations);
    }

    @Test
    void acceptsSingleValidEmailField() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("new.email@example.com");

        assertTrue(VALIDATOR.validate(request).isEmpty());
        assertTrue(request.hasEmail());
        assertFalse(request.hasAddress());
        assertFalse(request.hasPhone());
        assertFalse(request.hasCountry());
    }

    @Test
    void rejectsEmptyPatchWithoutAnyField() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();

        Set<ConstraintViolation<CustomerUpdateRequest>> violations = VALIDATOR.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().contains("at least one")));
    }

    @Test
    void rejectsExplicitNullEmail() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail(null);

        assertTrue(request.hasEmail());
        assertViolationOn(VALIDATOR.validate(request), "email");
    }

    @Test
    void rejectsExplicitNullAddress() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setAddress(null);

        assertViolationOn(VALIDATOR.validate(request), "address");
    }

    @Test
    void rejectsExplicitNullPhone() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setPhone(null);

        assertViolationOn(VALIDATOR.validate(request), "phone");
    }

    @Test
    void rejectsExplicitNullCountry() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setCountry(null);

        assertViolationOn(VALIDATOR.validate(request), "country");
    }

    @Test
    void rejectsBlankEmail() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("   ");

        assertTrue(request.hasEmail());
        assertViolationOn(VALIDATOR.validate(request), "email");
    }

    @Test
    void rejectsEmailWithInvalidFormat() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("invalid-email");

        assertViolationOn(VALIDATOR.validate(request), "email");
    }

    @Test
    void rejectsBlankAddress() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setAddress("  ");

        assertViolationOn(VALIDATOR.validate(request), "address");
    }

    @Test
    void rejectsAddressLongerThanLimit() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setAddress("a".repeat(256));

        assertViolationOn(VALIDATOR.validate(request), "address");
    }

    @Test
    void rejectsBlankPhone() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setPhone(" ");

        assertViolationOn(VALIDATOR.validate(request), "phone");
    }

    @Test
    void rejectsPhoneLongerThanLimit() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setPhone("1".repeat(31));

        assertViolationOn(VALIDATOR.validate(request), "phone");
    }

    @Test
    void rejectsCountryWithWrongLength() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setCountry("E");

        assertViolationOn(VALIDATOR.validate(request), "country");
    }

    @Test
    void rejectsCountryWithNonLetters() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setCountry("E1");

        assertViolationOn(VALIDATOR.validate(request), "country");
    }

    @Test
    void rejectsBlankCountry() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setCountry("  ");

        assertTrue(request.hasCountry());
        assertViolationOn(VALIDATOR.validate(request), "country");
    }

    @Test
    void normalizesEmailAddressAndCountry() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("  New.Email@Example.COM  ");
        request.setAddress("  Nueva dirección 45  ");
        request.setPhone("  +1 809 555 0100  ");
        request.setCountry(" do ");

        assertTrue(VALIDATOR.validate(request).isEmpty());
        assertEquals("new.email@example.com", request.getEmail());
        assertEquals("Nueva dirección 45", request.getAddress());
        assertEquals("+1 809 555 0100", request.getPhone());
        assertEquals("DO", request.getCountry());
    }

    @Test
    void acceptsAllFieldsWithValidValues() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("valid@example.com");
        request.setAddress("Calle 1");
        request.setPhone("+1 809 555 0100");
        request.setCountry("DO");

        assertTrue(VALIDATOR.validate(request).isEmpty());
        assertTrue(request.hasAnyField());
    }

    @Test
    void omittedFieldsRemainNullAndUntouched() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setCountry("ES");

        assertNull(request.getEmail());
        assertNull(request.getAddress());
        assertNull(request.getPhone());
        assertEquals("ES", request.getCountry());
        assertFalse(request.hasEmail());
        assertFalse(request.hasAddress());
        assertFalse(request.hasPhone());
        assertTrue(request.hasCountry());
    }

    @Test
    void displaysMultipleViolationsForMultipleInvalidFields() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("bad");
        request.setCountry("X");

        Set<ConstraintViolation<CustomerUpdateRequest>> violations = VALIDATOR.validate(request);
        assertViolationOn(violations, "email");
        assertViolationOn(violations, "country");
    }
}
