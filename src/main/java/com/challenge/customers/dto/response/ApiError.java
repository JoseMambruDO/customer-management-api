package com.challenge.customers.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "ApiError", description = "Consistent error response")
public record ApiError(
        @Schema(description = "Error timestamp in ISO-8601 UTC format", examples = "2026-12-24T15:30:00Z")
        String timestamp,

        @Schema(description = "HTTP status code", examples = "404")
        int status,

        @Schema(description = "Stable machine-readable error code", examples = "CUSTOMER_NOT_FOUND")
        String error,

        @Schema(description = "Human-readable error description", examples = "Customer not found")
        String message,

        @Schema(description = "Request path", examples = "/api/v1/customers/100")
        String path,

        @Schema(description = "Field-level validation errors, only present for validation failures")
        List<ValidationErrorDetail> details
) {
}
