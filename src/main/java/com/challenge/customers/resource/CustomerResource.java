package com.challenge.customers.resource;

import com.challenge.customers.dto.request.CustomerCreateRequest;
import com.challenge.customers.dto.request.CustomerUpdateRequest;
import com.challenge.customers.dto.response.ApiError;
import com.challenge.customers.dto.response.CustomerResponse;
import com.challenge.customers.exception.RequestBodyMissingException;
import com.challenge.customers.service.CustomerService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.net.URI;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.ExampleObject;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponses;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/v1/customers")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Customers")
public class CustomerResource {

    private static final String CUSTOMER_EXAMPLE = """
            {
              "id": 1,
              "firstName": "Laura",
              "secondName": "Sofía",
              "firstLastName": "Gómez",
              "secondLastName": "Pérez",
              "email": "laura.gomez@example.com",
              "address": "Calle Mayor 12, Madrid",
              "phone": "+34 612 345 678",
              "country": "ES",
              "demonym": "español"
            }
            """;

    @Inject
    CustomerService customerService;

    @Context
    UriInfo uriInfo;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Create a customer",
            description = "Creates a customer after validating the request and resolving the demonym "
                    + "(Spanish masculine form, falling back to English masculine form) from Countries API v5 "
                    + "using the ISO 3166-1 alpha-2 country code. ID and demonym are assigned by the server.")
    @APIResponses({
            @APIResponse(responseCode = "201", description = "Customer created",
                    headers = @Header(name = "Location", description = "URI of the created customer",
                            schema = @Schema(type = SchemaType.STRING)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = CustomerResponse.class),
                            examples = @ExampleObject(name = "Created customer", value = CUSTOMER_EXAMPLE))),
            @APIResponse(responseCode = "400", description = "Validation error or malformed JSON",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Validation error", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 400,
                                      "error": "VALIDATION_ERROR",
                                      "message": "Request validation failed",
                                      "path": "/api/v1/customers",
                                      "details": [
                                        {"field": "email", "message": "must be a well-formed email address"}
                                      ]
                                    }
                                    """))),
            @APIResponse(responseCode = "409", description = "Email already exists",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Duplicate email", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 409,
                                      "error": "EMAIL_ALREADY_EXISTS",
                                      "message": "A customer with the same email already exists",
                                      "path": "/api/v1/customers"
                                    }
                                    """))),
            @APIResponse(responseCode = "422", description = "Country does not exist or has no Spanish or English demonym",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Invalid country", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 422,
                                      "error": "INVALID_COUNTRY",
                                      "message": "Country code is not valid or does not exist",
                                      "path": "/api/v1/customers"
                                    }
                                    """))),
            @APIResponse(responseCode = "503", description = "Country provider unavailable after retry",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Provider unavailable", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 503,
                                      "error": "COUNTRY_PROVIDER_UNAVAILABLE",
                                      "message": "The country provider service is temporarily unavailable",
                                      "path": "/api/v1/customers"
                                    }
                                    """)))
    })
    public Response create(
            @Valid
            @RequestBody(description = "Customer data to create", required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = CustomerCreateRequest.class),
                            examples = @ExampleObject(name = "New customer", value = """
                                    {
                                      "firstName": "Laura",
                                      "secondName": "Sofía",
                                      "firstLastName": "Gómez",
                                      "secondLastName": "Pérez",
                                      "email": "Laura.Gomez@Example.com",
                                      "address": "Calle Mayor 12, Madrid",
                                      "phone": "+34 612 345 678",
                                      "country": "es"
                                    }
                                    """)))
            CustomerCreateRequest request) {
        if (request == null) {
            throw new RequestBodyMissingException();
        }
        CustomerResponse created = customerService.create(request);
        URI location = uriInfo.getAbsolutePathBuilder().path(String.valueOf(created.id())).build();
        return Response.created(location).entity(created).build();
    }

    @GET
    @Operation(summary = "List customers",
            description = "Returns all customers ordered by ID. When the optional country query parameter is provided, "
                    + "only customers whose normalized country code matches are returned.")
    @APIResponses({
            @APIResponse(responseCode = "200", description = "Customers found (possibly an empty list)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = CustomerResponse.class, type = SchemaType.ARRAY),
                            examples = @ExampleObject(name = "Customer list", value = "[" + CUSTOMER_EXAMPLE + "]"))),
            @APIResponse(responseCode = "400", description = "Invalid country filter",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Invalid filter", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 400,
                                      "error": "VALIDATION_ERROR",
                                      "message": "Query parameter 'country' must be a two-letter ISO 3166-1 alpha-2 code",
                                      "path": "/api/v1/customers"
                                    }
                                    """)))
    })
    public List<CustomerResponse> findAll(
            @Parameter(description = "Optional ISO 3166-1 alpha-2 country code", example = "ES")
            @QueryParam("country") String country) {
        return customerService.findAll(country);
    }

    @GET
    @Path("/{id}")
    @Operation(summary = "Get a customer by ID", description = "Returns a single customer by its identifier.")
    @APIResponses({
            @APIResponse(responseCode = "200", description = "Customer found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = CustomerResponse.class),
                            examples = @ExampleObject(name = "Customer", value = CUSTOMER_EXAMPLE))),
            @APIResponse(responseCode = "404", description = "Customer not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Customer not found", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 404,
                                      "error": "CUSTOMER_NOT_FOUND",
                                      "message": "Customer not found",
                                      "path": "/api/v1/customers/100"
                                    }
                                    """)))
    })
    public CustomerResponse findById(
            @Parameter(description = "Customer identifier", example = "1") @PathParam("id") Long id) {
        return customerService.findById(id);
    }

    @PATCH
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Partially update a customer",
            description = "Updates only email, address, phone and/or country. Omitted fields keep their current value; "
                    + "provided fields cannot be null or blank; names and last names are not modifiable. "
                    + "When country is provided, the demonym is resolved again before applying any change.")
    @APIResponses({
            @APIResponse(responseCode = "200", description = "Customer updated",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = CustomerResponse.class),
                            examples = @ExampleObject(name = "Updated customer", value = CUSTOMER_EXAMPLE))),
            @APIResponse(responseCode = "400", description = "Validation error, empty patch, null field or unknown field",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Validation error", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 400,
                                      "error": "VALIDATION_ERROR",
                                      "message": "Request validation failed",
                                      "path": "/api/v1/customers/1",
                                      "details": [
                                        {"field": "address", "message": "must not be null or blank when provided"}
                                      ]
                                    }
                                    """))),
            @APIResponse(responseCode = "404", description = "Customer not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Customer not found", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 404,
                                      "error": "CUSTOMER_NOT_FOUND",
                                      "message": "Customer not found",
                                      "path": "/api/v1/customers/100"
                                    }
                                    """))),
            @APIResponse(responseCode = "409", description = "Email already exists",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Duplicate email", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 409,
                                      "error": "EMAIL_ALREADY_EXISTS",
                                      "message": "A customer with the same email already exists",
                                      "path": "/api/v1/customers/1"
                                    }
                                    """))),
            @APIResponse(responseCode = "422", description = "Country does not exist or has no Spanish or English demonym",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Demonym unavailable", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 422,
                                      "error": "COUNTRY_DEMONYM_UNAVAILABLE",
                                      "message": "No Spanish or English demonym is available for the specified country",
                                      "path": "/api/v1/customers/1"
                                    }
                                    """))),
            @APIResponse(responseCode = "503", description = "Country provider unavailable after retry",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Provider unavailable", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 503,
                                      "error": "COUNTRY_PROVIDER_UNAVAILABLE",
                                      "message": "The country provider service is temporarily unavailable",
                                      "path": "/api/v1/customers/1"
                                    }
                                    """)))
    })
    public CustomerResponse update(
            @Parameter(description = "Customer identifier", example = "1") @PathParam("id") Long id,
            @Valid
            @RequestBody(description = "Fields to update; omitted fields are preserved", required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = CustomerUpdateRequest.class),
                            examples = @ExampleObject(name = "Update phone and country", value = """
                                    {
                                      "phone": "+1 809 555 0100",
                                      "country": "do"
                                    }
                                    """)))
            CustomerUpdateRequest request) {
        if (request == null) {
            throw new RequestBodyMissingException();
        }
        return customerService.update(id, request);
    }

    @DELETE
    @Path("/{id}")
    @Operation(summary = "Delete a customer", description = "Deletes a customer by its identifier.")
    @APIResponses({
            @APIResponse(responseCode = "204", description = "Customer deleted"),
            @APIResponse(responseCode = "404", description = "Customer not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON,
                            schema = @Schema(implementation = ApiError.class),
                            examples = @ExampleObject(name = "Customer not found", value = """
                                    {
                                      "timestamp": "2026-12-24T15:30:00Z",
                                      "status": 404,
                                      "error": "CUSTOMER_NOT_FOUND",
                                      "message": "Customer not found",
                                      "path": "/api/v1/customers/100"
                                    }
                                    """)))
    })
    public Response delete(
            @Parameter(description = "Customer identifier", example = "1") @PathParam("id") Long id) {
        customerService.delete(id);
        return Response.noContent().build();
    }
}
