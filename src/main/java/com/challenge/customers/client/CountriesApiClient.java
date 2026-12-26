package com.challenge.customers.client;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * Quarkus REST Client for Countries API v5.
 * The configured base URL already includes {@code /countries/v5}.
 */
@RegisterRestClient(configKey = "countries-api")
public interface CountriesApiClient {

    @GET
    @Path("/codes.alpha_2/{code}")
    Response findByAlpha2Code(@PathParam("code") String code, @HeaderParam("Authorization") String authorization);
}
