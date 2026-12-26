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

class CustomerCreateRequestValidationTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static CustomerCreateRequest valid() {
        return new CustomerCreateRequest("Laura", "Sofía", "Gómez", "Pérez",
                "laura.gomez@example.com", "Calle Mayor 12", "+34 612 345 678", "ES");
    }

    private static CustomerCreateRequest withFirstName(String firstName) {
        return new CustomerCreateRequest(firstName, "Sofía", "Gómez", "Pérez",
                "laura.gomez@example.com", "Calle Mayor 12", "+34 612 345 678", "ES");
    }

    private static CustomerCreateRequest withFirstLastName(String firstLastName) {
        return new CustomerCreateRequest("Laura", "Sofía", firstLastName, "Pérez",
                "laura.gomez@example.com", "Calle Mayor 12", "+34 612 345 678", "ES");
    }

    private static CustomerCreateRequest withEmail(String email) {
        return new CustomerCreateRequest("Laura", "Sofía", "Gómez", "Pérez",
                email, "Calle Mayor 12", "+34 612 345 678", "ES");
    }

    private static CustomerCreateRequest withAddress(String address) {
        return new CustomerCreateRequest("Laura", "Sofía", "Gómez", "Pérez",
                "laura.gomez@example.com", address, "+34 612 345 678", "ES");
    }

    private static CustomerCreateRequest withPhone(String phone) {
        return new CustomerCreateRequest("Laura", "Sofía", "Gómez", "Pérez",
                "laura.gomez@example.com", "Calle Mayor 12", phone, "ES");
    }

    private static CustomerCreateRequest withCountry(String country) {
        return new CustomerCreateRequest("Laura", "Sofía", "Gómez", "Pérez",
                "laura.gomez@example.com", "Calle Mayor 12", "+34 612 345 678", country);
    }

    private static void assertViolationOn(Set<ConstraintViolation<CustomerCreateRequest>> violations, String field) {
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals(field)),
                () -> "Expected violation on " + field + " but got " + violations);
    }

    @Test
    void acceptsValidRequest() {
        assertTrue(VALIDATOR.validate(valid()).isEmpty());
    }

    @Test
    void rejectsBlankFirstName() {
        assertViolationOn(VALIDATOR.validate(withFirstName("   ")), "firstName");
    }

    @Test
    void rejectsNullFirstName() {
        assertViolationOn(VALIDATOR.validate(withFirstName(null)), "firstName");
    }

    @Test
    void rejectsBlankFirstLastName() {
        assertViolationOn(VALIDATOR.validate(withFirstLastName("  ")), "firstLastName");
    }

    @Test
    void rejectsNullFirstLastName() {
        assertViolationOn(VALIDATOR.validate(withFirstLastName(null)), "firstLastName");
    }

    @Test
    void rejectsBlankEmail() {
        assertViolationOn(VALIDATOR.validate(withEmail("   ")), "email");
    }

    @Test
    void rejectsNullEmail() {
        assertViolationOn(VALIDATOR.validate(withEmail(null)), "email");
    }

    @Test
    void rejectsEmailWithInvalidFormat() {
        assertViolationOn(VALIDATOR.validate(withEmail("not-an-email")), "email");
    }

    @Test
    void rejectsBlankAddress() {
        assertViolationOn(VALIDATOR.validate(withAddress("   ")), "address");
    }

    @Test
    void rejectsNullAddress() {
        assertViolationOn(VALIDATOR.validate(withAddress(null)), "address");
    }

    @Test
    void rejectsBlankPhone() {
        assertViolationOn(VALIDATOR.validate(withPhone("   ")), "phone");
    }

    @Test
    void rejectsNullPhone() {
        assertViolationOn(VALIDATOR.validate(withPhone(null)), "phone");
    }

    @Test
    void rejectsCountryCodeWithOneLetter() {
        assertViolationOn(VALIDATOR.validate(withCountry("E")), "country");
    }

    @Test
    void rejectsCountryCodeWithThreeLetters() {
        assertViolationOn(VALIDATOR.validate(withCountry("ESP")), "country");
    }

    @Test
    void rejectsCountryCodeWithNonLetters() {
        assertViolationOn(VALIDATOR.validate(withCountry("E1")), "country");
    }

    @Test
    void rejectsBlankCountryCode() {
        assertViolationOn(VALIDATOR.validate(withCountry("  ")), "country");
    }

    @Test
    void rejectsNullCountryCode() {
        assertViolationOn(VALIDATOR.validate(withCountry(null)), "country");
    }

    @Test
    void allowsMissingOptionalSecondNameAndSecondLastName() {
        CustomerCreateRequest request = new CustomerCreateRequest("Laura", null, "Gómez", null,
                "laura.gomez@example.com", "Calle Mayor 12", "+34 612 345 678", "ES");

        assertTrue(VALIDATOR.validate(request).isEmpty());
        assertNull(request.secondName());
        assertNull(request.secondLastName());
    }

    @Test
    void normalizesOptionalBlankValuesToNull() {
        CustomerCreateRequest request = new CustomerCreateRequest("Laura", "   ", "Gómez", "",
                "laura.gomez@example.com", "Calle Mayor 12", "+34 612 345 678", "ES");

        assertTrue(VALIDATOR.validate(request).isEmpty());
        assertNull(request.secondName());
        assertNull(request.secondLastName());
    }

    @Test
    void normalizesTextFieldsEmailAndCountry() {
        CustomerCreateRequest request = new CustomerCreateRequest(
                "  Laura  ", "  Sofía ", "  Gómez  ", "  Pérez ",
                "  Laura.Gomez@Example.COM  ", "  Calle Mayor 12  ", "  +34 612 345 678  ", " es ");

        assertTrue(VALIDATOR.validate(request).isEmpty());
        assertEquals("Laura", request.firstName());
        assertEquals("Sofía", request.secondName());
        assertEquals("Gómez", request.firstLastName());
        assertEquals("Pérez", request.secondLastName());
        assertEquals("laura.gomez@example.com", request.email());
        assertEquals("Calle Mayor 12", request.address());
        assertEquals("+34 612 345 678", request.phone());
        assertEquals("ES", request.country());
    }

    @Test
    void rejectsFirstNameLongerThanOneHundredCharacters() {
        assertViolationOn(VALIDATOR.validate(withFirstName("a".repeat(101))), "firstName");
    }

    @Test
    void rejectsSecondNameLongerThanOneHundredCharacters() {
        CustomerCreateRequest request = new CustomerCreateRequest("Laura", "b".repeat(101), "Gómez", null,
                "laura.gomez@example.com", "Calle Mayor 12", "+34 612 345 678", "ES");

        assertViolationOn(VALIDATOR.validate(request), "secondName");
    }

    @Test
    void rejectsAddressLongerThanTwoHundredFiftyFiveCharacters() {
        assertViolationOn(VALIDATOR.validate(withAddress("a".repeat(256))), "address");
    }

    @Test
    void rejectsPhoneLongerThanThirtyCharacters() {
        assertViolationOn(VALIDATOR.validate(withPhone("1".repeat(31))), "phone");
    }

    @Test
    void rejectsEmailLongerThanTwoHundredFiftyFourCharacters() {
        String longEmail = "a".repeat(245) + "@example.com";
        CustomerCreateRequest request = withEmail(longEmail);

        Set<ConstraintViolation<CustomerCreateRequest>> violations = VALIDATOR.validate(request);
        assertViolationOn(violations, "email");
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().contains("254")));
    }
}
