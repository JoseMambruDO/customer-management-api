package com.challenge.customers.dto.response;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "ValidationErrorDetail", description = "Field-level validation failure")
public record ValidationErrorDetail(
        @Schema(description = "Field or property that failed validation", examples = "email")
        String field,

        @Schema(description = "Validation failure description", examples = "must be a well-formed email address")
        String message
) {
}
