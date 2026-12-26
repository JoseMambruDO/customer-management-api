package com.challenge.customers.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.challenge.customers.support.MockCountriesServer;
import com.challenge.customers.support.MockCountriesServer.MockResponse;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Exercises the Countries API integration policy end-to-end against the local
 * mock HTTP provider: retries, error classification and data consistency.
 */
@QuarkusTest
@QuarkusTestResource(MockCountriesServer.class)
class CountryProviderIntegrationTest {

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void cleanState() throws SQLException {
        MockCountriesServer.reset();
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM customers");
        }
    }

    private static String customerJson(String email, String country) {
        return """
                {
                  "firstName": "Laura",
                  "secondName": "Sofía",
                  "firstLastName": "Gómez",
                  "secondLastName": "Pérez",
                  "email": "%s",
                  "address": "Calle Mayor 12, Madrid",
                  "phone": "+34 612 345 678",
                  "country": "%s"
                }
                """.formatted(email, country);
    }

    private static ValidatableResponse create(String email, String country) {
        return given()
                .contentType(ContentType.JSON)
                .body(customerJson(email, country))
                .when().post("/api/v1/customers")
                .then();
    }

    private static int createExistingCustomer(String email, String country) {
        return create(email, country)
                .statusCode(201)
                .extract().path("id");
    }

    private static ValidatableResponse patch(int id, String body) {
        return given()
                .contentType(ContentType.JSON)
                .body(body)
                .when().patch("/api/v1/customers/{id}", id)
                .then();
    }

    private int customerCount() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM customers")) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }

    private static void assertProviderError(ValidatableResponse response, int expectedAttempts) {
        response.statusCode(503)
                .body("timestamp", not(emptyOrNullString()))
                .body("status", equalTo(503))
                .body("error", equalTo("COUNTRY_PROVIDER_UNAVAILABLE"))
                .body("message", equalTo("The country provider service is temporarily unavailable"))
                .body("path", equalTo("/api/v1/customers"))
                .body(not(containsString("test-token")))
                .body(not(containsString("CountriesApi")))
                .body(not(containsString("Exception")));
        assertEquals(expectedAttempts, MockCountriesServer.requestCount());
    }

    @Test
    void unauthorizedProviderResponseIsNotRetriedAndCustomerIsNotPersisted() throws SQLException {
        MockCountriesServer.setResponder(request ->
                MockResponse.error(401, "auth.invalid_key", "Missing or invalid API key"));

        assertProviderError(create("laura@example.com", "ES"), 1);
        assertEquals(0, customerCount());
    }

    @Test
    void forbiddenProviderResponseIsNotRetriedAndCustomerIsNotPersisted() throws SQLException {
        MockCountriesServer.setResponder(request ->
                MockResponse.error(403, "account.frozen", "Account frozen"));

        assertProviderError(create("laura@example.com", "ES"), 1);
        assertEquals(0, customerCount());
    }

    @Test
    void rateLimitedProviderResponseIsNotRetriedAndCustomerIsNotPersisted() throws SQLException {
        MockCountriesServer.setResponder(request ->
                MockResponse.error(429, "rate.limited", "Too many requests"));

        assertProviderError(create("laura@example.com", "ES"), 1);
        assertEquals(0, customerCount());
    }

    @Test
    void unexpectedClientErrorFromProviderIsNotRetried() {
        MockCountriesServer.setResponder(request ->
                MockResponse.error(400, "general.bad_request", "Bad request"));

        assertProviderError(create("laura@example.com", "ES"), 1);
    }

    @Test
    void unknownCountryReturns422WithoutRetryAndWithoutPersisting() throws SQLException {
        MockCountriesServer.setResponder(request ->
                MockResponse.error(404, "country.not_found", "Country not found"));

        create("laura@example.com", "ZZ")
                .statusCode(422)
                .body("status", equalTo(422))
                .body("error", equalTo("INVALID_COUNTRY"))
                .body("message", equalTo("Country code is not valid or does not exist"))
                .body("path", equalTo("/api/v1/customers"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals(0, customerCount());
    }

    @Test
    void emptyObjectsResponseReturns422InvalidCountryWithoutRetry() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.okEmptyObjects());

        create("laura@example.com", "ES")
                .statusCode(422)
                .body("error", equalTo("INVALID_COUNTRY"))
                .body("path", equalTo("/api/v1/customers"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals(0, customerCount());
    }

    @Test
    void fallsBackToEnglishDemonymWhenSpanishIsMissing() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.okWithEnglishFallbackDemonym("ES", "Testlander"));

        create("laura@example.com", "ES")
                .statusCode(201)
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("Testlander"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals(1, customerCount());
    }

    @Test
    void usesRealDominicanRepublicPayloadWithoutSpanishDemonym() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.okDominicanRepublicWithoutSpanishDemonym());

        create("laura@example.com", "DO")
                .statusCode(201)
                .body("country", equalTo("DO"))
                .body("demonym", equalTo("Dominican"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals(1, customerCount());
    }

    @Test
    void blankSpanishMasculineFallsBackToEnglishDemonym() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.okWithBlankSpanishMasculine("ES"));

        create("laura@example.com", "ES")
                .statusCode(201)
                .body("demonym", equalTo("Testlander"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals(1, customerCount());
    }

    @Test
    void missingSpanishAndEnglishDemonymsReturn422WithoutRetryAndWithoutPersisting() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.okWithoutSpanishOrEnglishDemonyms("ES"));

        create("laura@example.com", "ES")
                .statusCode(422)
                .body("status", equalTo(422))
                .body("error", equalTo("COUNTRY_DEMONYM_UNAVAILABLE"))
                .body("message", equalTo("No Spanish or English demonym is available for the specified country"))
                .body("path", equalTo("/api/v1/customers"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals(0, customerCount());
    }

    @Test
    void blankSpanishAndEnglishDemonymsReturn422WithoutRetryAndWithoutPersisting() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.okWithBlankSpanishAndEnglishMasculine("ES"));

        create("laura@example.com", "ES")
                .statusCode(422)
                .body("error", equalTo("COUNTRY_DEMONYM_UNAVAILABLE"))
                .body("message", equalTo("No Spanish or English demonym is available for the specified country"))
                .body("path", equalTo("/api/v1/customers"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals(0, customerCount());
    }

    @Test
    void malformedProviderPayloadReturns503WithoutRetryAndWithoutPersisting() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.malformedJson());

        assertProviderError(create("laura@example.com", "ES"), 1);
        assertEquals(0, customerCount());
    }

    @Test
    void retriesOnceAfterServerErrorAndSucceedsOnSecondAttempt() throws SQLException {
        AtomicInteger attempts = new AtomicInteger();
        MockCountriesServer.setResponder(request -> attempts.getAndIncrement() == 0
                ? MockResponse.error(503, "server.unavailable", "Temporarily unavailable")
                : MockResponse.ok("ES", "español"));

        create("laura@example.com", "ES")
                .statusCode(201)
                .body("demonym", equalTo("español"));

        assertEquals(2, MockCountriesServer.requestCount());
        assertEquals(1, customerCount());
    }

    @Test
    void givesUpAfterTwoServerErrorsAndDoesNotPersist() throws SQLException {
        MockCountriesServer.setResponder(request ->
                MockResponse.error(500, "server.error", "Internal server error"));

        assertProviderError(create("laura@example.com", "ES"), 2);
        assertEquals(0, customerCount());
    }

    @Test
    void retriesOnceAfterReadTimeoutAndSucceedsOnSecondAttempt() throws SQLException {
        AtomicInteger attempts = new AtomicInteger();
        MockCountriesServer.setResponder(request -> attempts.getAndIncrement() == 0
                ? MockResponse.delayed(200, MockResponse.ok("CA", "canadiense").body(), 1500)
                : MockResponse.ok("CA", "canadiense"));

        create("laura@example.com", "CA")
                .statusCode(201)
                .body("demonym", equalTo("canadiense"));

        assertEquals(2, MockCountriesServer.requestCount());
        assertEquals(1, customerCount());
    }

    @Test
    void givesUpAfterTwoReadTimeoutsAndDoesNotPersist() throws SQLException {
        MockCountriesServer.setResponder(request ->
                MockResponse.delayed(200, MockResponse.ok("ES", "español").body(), 1500));

        assertProviderError(create("laura@example.com", "ES"), 2);
        assertEquals(0, customerCount());
    }

    @Test
    void retriesOnceAfterDroppedConnectionAndSucceedsOnSecondAttempt() throws SQLException {
        AtomicInteger attempts = new AtomicInteger();
        MockCountriesServer.setResponder(request -> attempts.getAndIncrement() == 0
                ? MockResponse.droppedConnection()
                : MockResponse.ok("DO", "dominicano"));

        create("laura@example.com", "DO")
                .statusCode(201)
                .body("demonym", equalTo("dominicano"));

        assertEquals(2, MockCountriesServer.requestCount());
        assertEquals(1, customerCount());
    }

    @Test
    void givesUpAfterTwoDroppedConnectionsAndDoesNotPersist() throws SQLException {
        MockCountriesServer.setResponder(request -> MockResponse.droppedConnection());

        assertProviderError(create("laura@example.com", "ES"), 2);
        assertEquals(0, customerCount());
    }

    @Test
    void usesSpanishMasculineDemonymTrimmedFromProviderPayload() {
        MockCountriesServer.setResponder(request ->
                MockResponse.okWithSpanishDemonym("MX", "  mexicano  ", "mexicana"));

        create("laura@example.com", "MX")
                .statusCode(201)
                .body("country", equalTo("MX"))
                .body("demonym", equalTo("mexicano"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals("GET", MockCountriesServer.requests().getFirst().method());
        assertEquals("/countries/v5/codes.alpha_2/MX", MockCountriesServer.requests().getFirst().path());
        assertEquals("Bearer test-token", MockCountriesServer.requests().getFirst().authorization());
    }

    @Test
    void failedCountryPatchOnAuthenticationErrorLeavesCustomerUnchanged() throws SQLException {
        int id = createExistingCustomer("laura@example.com", "ES");
        MockCountriesServer.reset();
        MockCountriesServer.setResponder(request ->
                MockResponse.error(401, "auth.invalid_key", "Missing or invalid API key"));

        patch(id, """
                {"email":"cambiada@example.com","address":"Calle Nueva 1","phone":"+1 809 555 0100","country":"CA"}
                """).statusCode(503)
                .body("error", equalTo("COUNTRY_PROVIDER_UNAVAILABLE"))
                .body("path", equalTo("/api/v1/customers/" + id));

        assertEquals(1, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("email", equalTo("laura@example.com"))
                .body("address", equalTo("Calle Mayor 12, Madrid"))
                .body("phone", equalTo("+34 612 345 678"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));
        assertEquals(1, customerCount());
    }

    @Test
    void failedCountryPatchAfterServerErrorsLeavesCustomerUnchanged() throws SQLException {
        int id = createExistingCustomer("laura@example.com", "ES");
        MockCountriesServer.reset();
        MockCountriesServer.setResponder(request ->
                MockResponse.error(500, "server.error", "Internal server error"));

        patch(id, "{\"email\":\"cambiada@example.com\",\"country\":\"CA\"}")
                .statusCode(503)
                .body("error", equalTo("COUNTRY_PROVIDER_UNAVAILABLE"))
                .body("path", equalTo("/api/v1/customers/" + id));

        assertEquals(2, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("email", equalTo("laura@example.com"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));
        assertEquals(1, customerCount());
    }

    @Test
    void failedCountryPatchOnTimeoutLeavesCustomerUnchanged() throws SQLException {
        int id = createExistingCustomer("laura@example.com", "ES");
        MockCountriesServer.reset();
        MockCountriesServer.setResponder(request ->
                MockResponse.delayed(200, MockResponse.ok("CA", "canadiense").body(), 1500));

        patch(id, "{\"email\":\"cambiada@example.com\",\"country\":\"CA\"}")
                .statusCode(503)
                .body("error", equalTo("COUNTRY_PROVIDER_UNAVAILABLE"))
                .body("path", equalTo("/api/v1/customers/" + id));

        assertEquals(2, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("email", equalTo("laura@example.com"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));
    }

    @Test
    void countryPatchWithUnknownCountryReturns422AndLeavesCustomerUnchanged() throws SQLException {
        int id = createExistingCustomer("laura@example.com", "ES");
        MockCountriesServer.reset();

        patch(id, "{\"email\":\"cambiada@example.com\",\"country\":\"ZZ\"}")
                .statusCode(422)
                .body("error", equalTo("INVALID_COUNTRY"))
                .body("path", equalTo("/api/v1/customers/" + id));

        assertEquals(1, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("email", equalTo("laura@example.com"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));
    }

    @Test
    void countryPatchWithoutSpanishOrEnglishDemonymReturns422AndLeavesCustomerUnchanged() throws SQLException {
        int id = createExistingCustomer("laura@example.com", "ES");
        MockCountriesServer.reset();
        MockCountriesServer.setResponder(request -> MockResponse.okWithoutSpanishOrEnglishDemonyms("CA"));

        patch(id, "{\"address\":\"Calle Nueva 1\",\"country\":\"CA\"}")
                .statusCode(422)
                .body("error", equalTo("COUNTRY_DEMONYM_UNAVAILABLE"))
                .body("message", equalTo("No Spanish or English demonym is available for the specified country"))
                .body("path", equalTo("/api/v1/customers/" + id));

        assertEquals(1, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("address", equalTo("Calle Mayor 12, Madrid"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));
    }

    @Test
    void countryPatchWithoutSpanishDemonymFallsBackToEnglishAndUpdatesCustomer() throws SQLException {
        int id = createExistingCustomer("laura@example.com", "ES");
        MockCountriesServer.reset();
        MockCountriesServer.setResponder(request -> MockResponse.okWithEnglishFallbackDemonym("CA", "Canadian"));

        patch(id, "{\"address\":\"Calle Nueva 1\",\"country\":\"CA\"}")
                .statusCode(200)
                .body("email", equalTo("laura@example.com"))
                .body("address", equalTo("Calle Nueva 1"))
                .body("phone", equalTo("+34 612 345 678"))
                .body("country", equalTo("CA"))
                .body("demonym", equalTo("Canadian"));

        assertEquals(1, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("address", equalTo("Calle Nueva 1"))
                .body("country", equalTo("CA"))
                .body("demonym", equalTo("Canadian"));
    }

    @Test
    void errorResponseDoesNotLeakProviderTokenOrInternalDetails() {
        MockCountriesServer.setResponder(request ->
                MockResponse.error(401, "auth.invalid_key", "Missing or invalid API key"));

        String body = create("laura@example.com", "ES")
                .statusCode(503)
                .extract().asString();

        assertFalse(body.contains(MockCountriesServer.TOKEN));
        assertFalse(body.contains("test-token"));
        assertFalse(body.contains("com.challenge"));
        assertFalse(body.contains("SQL"));
        assertFalse(body.contains("trace"));
    }
}
