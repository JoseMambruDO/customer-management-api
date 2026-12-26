package com.challenge.customers.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "CustomerCreateRequest", description = "Data required to create a customer. ID and demonym are assigned by the server.")
public record CustomerCreateRequest(
        @Schema(description = "First given name", examples = "Laura", maxLength = 100)
        @NotBlank(message = "must not be blank")
        @Size(max = 100, message = "must be at most 100 characters")
        String firstName,

        @Schema(description = "Second given name", examples = "Sofía", maxLength = 100, nullable = true)
        @Size(max = 100, message = "must be at most 100 characters")
        String secondName,

        @Schema(description = "First family name", examples = "Gómez", maxLength = 100)
        @NotBlank(message = "must not be blank")
        @Size(max = 100, message = "must be at most 100 characters")
        String firstLastName,

        @Schema(description = "Second family name", examples = "Pérez", maxLength = 100, nullable = true)
        @Size(max = 100, message = "must be at most 100 characters")
        String secondLastName,

        @Schema(description = "Unique email address", examples = "Laura.Gomez@Example.com", maxLength = 254)
        @NotBlank(message = "must not be blank")
        @Email(message = "must be a well-formed email address")
        @Size(max = 254, message = "must be at most 254 characters")
        String email,

        @Schema(description = "Street address", examples = "Calle Mayor 12, Madrid", maxLength = 255)
        @NotBlank(message = "must not be blank")
        @Size(max = 255, message = "must be at most 255 characters")
        String address,

        @Schema(description = "Contact phone number", examples = "+34 612 345 678", maxLength = 30)
        @NotBlank(message = "must not be blank")
        @Size(max = 30, message = "must be at most 30 characters")
        String phone,

        @Schema(description = "ISO 3166-1 alpha-2 country code", examples = "es", minLength = 2, maxLength = 2)
        @NotBlank(message = "must not be blank")
        @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter ISO 3166-1 alpha-2 code")
        String country
) {

    public CustomerCreateRequest {
        firstName = RequestNormalizer.trimToNull(firstName);
        secondName = RequestNormalizer.trimToNull(secondName);
        firstLastName = RequestNormalizer.trimToNull(firstLastName);
        secondLastName = RequestNormalizer.trimToNull(secondLastName);
        email = RequestNormalizer.normalizeEmail(email);
        address = RequestNormalizer.trimToNull(address);
        phone = RequestNormalizer.trimToNull(phone);
        country = RequestNormalizer.normalizeCountry(country);
    }
}
