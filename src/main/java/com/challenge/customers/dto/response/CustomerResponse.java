package com.challenge.customers.dto.response;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "CustomerResponse", description = "Customer data returned by the API")
public record CustomerResponse(
        @Schema(description = "Customer identifier", examples = "1")
        Long id,

        @Schema(description = "First given name", examples = "Laura")
        String firstName,

        @Schema(description = "Second given name", examples = "Sofía", nullable = true)
        String secondName,

        @Schema(description = "First family name", examples = "Gómez")
        String firstLastName,

        @Schema(description = "Second family name", examples = "Pérez", nullable = true)
        String secondLastName,

        @Schema(description = "Normalized email address", examples = "laura.gomez@example.com")
        String email,

        @Schema(description = "Street address", examples = "Calle Mayor 12, Madrid")
        String address,

        @Schema(description = "Contact phone number", examples = "+34 612 345 678")
        String phone,

        @Schema(description = "ISO 3166-1 alpha-2 country code", examples = "ES")
        String country,

        @Schema(description = "Demonym obtained from Countries API, masculine form: Spanish when available, otherwise English", examples = "español")
        String demonym
) {
}
