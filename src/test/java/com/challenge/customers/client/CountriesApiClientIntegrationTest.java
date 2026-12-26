package com.challenge.customers.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.challenge.customers.client.dto.CountriesApiResponse;
import com.challenge.customers.support.MockCountriesServer;
import com.challenge.customers.support.MockCountriesServer.MockResponse;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies the real Quarkus REST Client against the mock Countries API v5 HTTP
 * server: URL shape, bearer header, JSON mapping and transport exceptions.
 */
@QuarkusTest
@QuarkusTestResource(MockCountriesServer.class)
class CountriesApiClientIntegrationTest {

    @RestClient
    CountriesApiClient client;

    @BeforeEach
    void resetMock() {
        MockCountriesServer.reset();
    }

    @Test
    void callsDocumentedEndpointWithBearerTokenAndMapsSpanishAndEnglishDemonyms() {
        try (Response response = client.findByAlpha2Code("CA", "Bearer " + MockCountriesServer.TOKEN)) {
            assertEquals(200, response.getStatus());

            CountriesApiResponse body = response.readEntity(CountriesApiResponse.class);

            assertNotNull(body);
            assertNotNull(body.data());
            assertEquals(1, body.data().objects().size());
            assertEquals("canadiense", body.data().objects().getFirst().demonyms().spa().m());
            assertEquals("Testlander", body.data().objects().getFirst().demonyms().eng().m());
        }

        assertEquals(1, MockCountriesServer.requestCount());
        MockCountriesServer.RecordedRequest recorded = MockCountriesServer.requests().getFirst();
        assertEquals("GET", recorded.method());
        assertEquals("/countries/v5/codes.alpha_2/CA", recorded.path());
        assertEquals("Bearer " + MockCountriesServer.TOKEN, recorded.authorization());
    }

    @Test
    void ignoresUnknownProviderFieldsWhenMappingResponse() {
        try (Response response = client.findByAlpha2Code("ES", "Bearer " + MockCountriesServer.TOKEN)) {
            CountriesApiResponse body = response.readEntity(CountriesApiResponse.class);
            assertEquals("español", body.data().objects().getFirst().demonyms().spa().m());
        }
    }

    @Test
    void throwsWebApplicationExceptionWithNotFoundStatusForUnknownCountry() {
        WebApplicationException exception = assertThrows(WebApplicationException.class,
                () -> client.findByAlpha2Code("ZZ", "Bearer " + MockCountriesServer.TOKEN).close());

        try (Response response = exception.getResponse()) {
            assertEquals(404, response.getStatus());
            assertTrue(response.readEntity(String.class).contains("country.not_found"));
        }
        assertEquals("/countries/v5/codes.alpha_2/ZZ", MockCountriesServer.requests().getFirst().path());
    }

    @Test
    void throwsWebApplicationExceptionWithUnauthorizedStatusWhenTokenDoesNotMatch() {
        WebApplicationException exception = assertThrows(WebApplicationException.class,
                () -> client.findByAlpha2Code("ES", "Bearer wrong-token").close());

        try (Response response = exception.getResponse()) {
            assertEquals(401, response.getStatus());
            assertTrue(response.readEntity(String.class).contains("auth.invalid_key"));
        }
        assertEquals("Bearer wrong-token", MockCountriesServer.requests().getFirst().authorization());
    }

    @Test
    void throwsProcessingExceptionWhenProviderExceedsReadTimeout() {
        MockCountriesServer.setResponder(request ->
                MockResponse.delayed(200, MockResponse.ok("ES", "español").body(), 1500));

        ProcessingException exception = assertThrows(ProcessingException.class,
                () -> client.findByAlpha2Code("ES", "Bearer " + MockCountriesServer.TOKEN).close());
        assertTrue(hasTimeoutCause(exception), "Expected a timeout cause in the exception chain");
    }

    @Test
    void throwsProcessingExceptionWhenProviderDropsConnection() {
        MockCountriesServer.setResponder(request -> MockResponse.droppedConnection());

        assertThrows(ProcessingException.class,
                () -> client.findByAlpha2Code("ES", "Bearer " + MockCountriesServer.TOKEN).close());
    }

    @Test
    void readEntityFailsOnMalformedProviderPayload() {
        MockCountriesServer.setResponder(request -> MockResponse.malformedJson());

        try (Response response = client.findByAlpha2Code("ES", "Bearer " + MockCountriesServer.TOKEN)) {
            assertEquals(200, response.getStatus());
            assertThrows(RuntimeException.class, () -> response.readEntity(CountriesApiResponse.class));
        }
    }

    private static boolean hasTimeoutCause(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current instanceof java.net.SocketTimeoutException
                    || current instanceof java.util.concurrent.TimeoutException
                    || current.getClass().getSimpleName().contains("Timeout")) {
                return true;
            }
        }
        return false;
    }
}
