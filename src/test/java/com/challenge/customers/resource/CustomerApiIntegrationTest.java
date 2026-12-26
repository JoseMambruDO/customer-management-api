package com.challenge.customers.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.challenge.customers.support.MockCountriesServer;
import com.challenge.customers.support.MockCountriesServer.MockResponse;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(MockCountriesServer.class)
class CustomerApiIntegrationTest {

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

    private static String validCustomerJson(String email, String country) {
        return """
                {
                  "firstName": "  Laura  ",
                  "secondName": "Sofía",
                  "firstLastName": "  Gómez ",
                  "secondLastName": "Pérez",
                  "email": "%s",
                  "address": "  Calle Mayor 12, Madrid ",
                  "phone": " +34 612 345 678 ",
                  "country": "%s"
                }
                """.formatted(email, country);
    }

    private static int createCustomer(String email, String country) {
        return given()
                .contentType(ContentType.JSON)
                .body(validCustomerJson(email, country))
                .when().post("/api/v1/customers")
                .then().statusCode(201)
                .extract().path("id");
    }

    private static ValidatableResponse postRaw(String body) {
        return given()
                .contentType(ContentType.JSON)
                .body(body)
                .when().post("/api/v1/customers")
                .then();
    }

    private static ValidatableResponse patchRaw(int id, String body) {
        return given()
                .contentType(ContentType.JSON)
                .body(body)
                .when().patch("/api/v1/customers/{id}", id)
                .then();
    }

    private static ValidatableResponse assertError(ValidatableResponse response, int status, String code, String path) {
        return response.statusCode(status)
                .body("timestamp", not(emptyOrNullString()))
                .body("status", equalTo(status))
                .body("error", equalTo(code))
                .body("message", not(emptyOrNullString()))
                .body("path", equalTo(path));
    }

    @Test
    void createsValidCustomerAndNormalizesData() {
        ValidatableResponse response = given()
                .contentType(ContentType.JSON)
                .body(validCustomerJson("  Laura.Gomez@Example.COM  ", " es "))
                .when().post("/api/v1/customers")
                .then()
                .statusCode(201)
                .header("Location", containsString("/api/v1/customers/"))
                .body("id", notNullValue())
                .body("firstName", equalTo("Laura"))
                .body("secondName", equalTo("Sofía"))
                .body("firstLastName", equalTo("Gómez"))
                .body("secondLastName", equalTo("Pérez"))
                .body("email", equalTo("laura.gomez@example.com"))
                .body("address", equalTo("Calle Mayor 12, Madrid"))
                .body("phone", equalTo("+34 612 345 678"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));

        int id = response.extract().path("id");
        response.header("Location", containsString("/api/v1/customers/" + id));
        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals("/countries/v5/codes.alpha_2/ES", MockCountriesServer.requests().getFirst().path());
    }

    @Test
    void createsCustomerWithoutOptionalSecondNames() {
        String body = """
                {
                  "firstName": "Carlos",
                  "firstLastName": "Ramírez",
                  "email": "carlos.ramirez@example.com",
                  "address": "Av. Principal 10",
                  "phone": "+1 809 555 0101",
                  "country": "DO"
                }
                """;

        postRaw(body)
                .statusCode(201)
                .body("secondName", nullValue())
                .body("secondLastName", nullValue())
                .body("country", equalTo("DO"))
                .body("demonym", equalTo("dominicano"));
    }

    @Test
    void rejectsBlankFirstName() {
        String body = validCustomerJson("laura@example.com", "ES").replace("\"  Laura  \"", "\"   \"");

        assertError(postRaw(body), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("firstName"));
        assertEquals(0, MockCountriesServer.requestCount());
    }

    @Test
    void rejectsBlankFirstLastName() {
        String body = validCustomerJson("laura@example.com", "ES").replace("\"  Gómez \"", "\"   \"");

        assertError(postRaw(body), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("firstLastName"));
    }

    @Test
    void rejectsEmptyEmail() {
        String body = validCustomerJson("", "ES");

        assertError(postRaw(body), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("email"));
    }

    @Test
    void rejectsInvalidEmailFormat() {
        String body = validCustomerJson("not-an-email", "ES");

        assertError(postRaw(body), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("email"));
    }

    @Test
    void rejectsBlankAddress() {
        String body = validCustomerJson("laura@example.com", "ES").replace("\"  Calle Mayor 12, Madrid \"", "\"   \"");

        assertError(postRaw(body), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("address"));
    }

    @Test
    void rejectsBlankPhone() {
        String body = validCustomerJson("laura@example.com", "ES").replace("\" +34 612 345 678 \"", "\"   \"");

        assertError(postRaw(body), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("phone"));
    }

    @Test
    void rejectsCountryCodeWithIncorrectLength() {
        assertError(postRaw(validCustomerJson("laura@example.com", "E")), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("country"));
        assertError(postRaw(validCustomerJson("laura2@example.com", "ESP")), 400, "VALIDATION_ERROR", "/api/v1/customers")
                .body("details.field", hasItem("country"));
    }

    @Test
    void rejectsUnknownFieldInCreateRequest() {
        String body = """
                {
                  "firstName": "Laura",
                  "firstLastName": "Gómez",
                  "email": "laura@example.com",
                  "address": "Calle 1",
                  "phone": "+1 809 555 0100",
                  "country": "ES",
                  "demonym": "inventado"
                }
                """;

        postRaw(body).statusCode(400)
                .body("status", equalTo(400))
                .body("path", equalTo("/api/v1/customers"))
                .body("message", not(emptyOrNullString()));
    }

    @Test
    void rejectsServerAssignedIdInCreateRequest() {
        String body = """
                {
                  "id": 500,
                  "firstName": "Laura",
                  "firstLastName": "Gómez",
                  "email": "laura@example.com",
                  "address": "Calle 1",
                  "phone": "+1 809 555 0100",
                  "country": "ES"
                }
                """;

        postRaw(body).statusCode(400)
                .body("status", equalTo(400))
                .body("path", equalTo("/api/v1/customers"));
    }

    @Test
    void rejectsDuplicateEmailEvenWithDifferentCase() {
        createCustomer("laura.gomez@example.com", "ES");

        assertError(postRaw(validCustomerJson("  LAURA.GOMEZ@EXAMPLE.COM ", "CA")),
                409, "EMAIL_ALREADY_EXISTS", "/api/v1/customers");
        assertEquals(1, MockCountriesServer.requestCount());
    }

    @Test
    void returns400ForMalformedJsonBody() {
        postRaw("{ this is not json")
                .statusCode(400)
                .body("status", equalTo(400))
                .body("error", equalTo("MALFORMED_REQUEST"))
                .body("message", not(emptyOrNullString()))
                .body("path", equalTo("/api/v1/customers"));
    }

    @Test
    void returns400WhenBodyIsMissing() {
        given().contentType(ContentType.JSON)
                .when().post("/api/v1/customers")
                .then().statusCode(400)
                .body("status", equalTo(400))
                .body("error", equalTo("MALFORMED_REQUEST"))
                .body("path", equalTo("/api/v1/customers"));
    }

    @Test
    void listsCustomersOrderedById() {
        given().when().get("/api/v1/customers").then().statusCode(200).body("$", hasSize(0));

        int firstId = createCustomer("first@example.com", "ES");
        int secondId = createCustomer("second@example.com", "CA");

        given().when().get("/api/v1/customers")
                .then().statusCode(200)
                .body("$", hasSize(2))
                .body("id[0]", equalTo(firstId))
                .body("id[1]", equalTo(secondId))
                .body("email[0]", equalTo("first@example.com"))
                .body("email[1]", equalTo("second@example.com"));
    }

    @Test
    void filtersCustomersByCountryIgnoringCase() {
        createCustomer("spain@example.com", "ES");
        createCustomer("canada@example.com", "CA");

        given().queryParam("country", " es ")
                .when().get("/api/v1/customers")
                .then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].email", equalTo("spain@example.com"))
                .body("[0].country", equalTo("ES"))
                .body("[0].demonym", equalTo("español"));
    }

    @Test
    void returnsEmptyListWhenCountryFilterHasNoMatches() {
        createCustomer("spain@example.com", "ES");

        given().queryParam("country", "ZZ")
                .when().get("/api/v1/customers")
                .then().statusCode(200)
                .body("$", hasSize(0));
    }

    @Test
    void rejectsInvalidCountryFilter() {
        given().queryParam("country", "ESP")
                .when().get("/api/v1/customers")
                .then().statusCode(400)
                .body("status", equalTo(400))
                .body("error", equalTo("VALIDATION_ERROR"))
                .body("path", equalTo("/api/v1/customers"));
    }

    @Test
    void getsExistingCustomerById() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("id", equalTo(id))
                .body("firstName", equalTo("Laura"))
                .body("secondName", equalTo("Sofía"))
                .body("firstLastName", equalTo("Gómez"))
                .body("secondLastName", equalTo("Pérez"))
                .body("email", equalTo("laura.gomez@example.com"))
                .body("address", equalTo("Calle Mayor 12, Madrid"))
                .body("phone", equalTo("+34 612 345 678"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));
    }

    @Test
    void returns404ForUnknownCustomerId() {
        assertError(given().when().get("/api/v1/customers/{id}", 999999).then(),
                404, "CUSTOMER_NOT_FOUND", "/api/v1/customers/999999");
    }

    @Test
    void patchUpdatesOnlyEmailWithoutCallingCountryProvider() {
        int id = createCustomer("laura.gomez@example.com", "ES");
        MockCountriesServer.reset();

        patchRaw(id, "{\"email\":\"  Nuevo.Correo@Example.COM \"}")
                .statusCode(200)
                .body("email", equalTo("nuevo.correo@example.com"))
                .body("firstName", equalTo("Laura"))
                .body("secondName", equalTo("Sofía"))
                .body("firstLastName", equalTo("Gómez"))
                .body("secondLastName", equalTo("Pérez"))
                .body("address", equalTo("Calle Mayor 12, Madrid"))
                .body("phone", equalTo("+34 612 345 678"))
                .body("country", equalTo("ES"))
                .body("demonym", equalTo("español"));
        assertEquals(0, MockCountriesServer.requestCount());
    }

    @Test
    void patchUpdatesOnlyAddress() {
        int id = createCustomer("laura.gomez@example.com", "ES");
        MockCountriesServer.reset();

        patchRaw(id, "{\"address\":\"  Avenida Independencia 45  \"}")
                .statusCode(200)
                .body("address", equalTo("Avenida Independencia 45"))
                .body("email", equalTo("laura.gomez@example.com"))
                .body("phone", equalTo("+34 612 345 678"))
                .body("country", equalTo("ES"));
        assertEquals(0, MockCountriesServer.requestCount());
    }

    @Test
    void patchUpdatesOnlyPhone() {
        int id = createCustomer("laura.gomez@example.com", "ES");
        MockCountriesServer.reset();

        patchRaw(id, "{\"phone\":\" +1 809 555 0100 \"}")
                .statusCode(200)
                .body("phone", equalTo("+1 809 555 0100"))
                .body("email", equalTo("laura.gomez@example.com"))
                .body("address", equalTo("Calle Mayor 12, Madrid"))
                .body("country", equalTo("ES"));
        assertEquals(0, MockCountriesServer.requestCount());
    }

    @Test
    void patchUpdatesCountryAndRefreshesDemonym() {
        int id = createCustomer("laura.gomez@example.com", "ES");
        MockCountriesServer.reset();

        patchRaw(id, "{\"country\":\" do \"}")
                .statusCode(200)
                .body("country", equalTo("DO"))
                .body("demonym", equalTo("dominicano"))
                .body("email", equalTo("laura.gomez@example.com"))
                .body("address", equalTo("Calle Mayor 12, Madrid"))
                .body("phone", equalTo("+34 612 345 678"));

        assertEquals(1, MockCountriesServer.requestCount());
        assertEquals("/countries/v5/codes.alpha_2/DO", MockCountriesServer.requests().getFirst().path());
        assertEquals("Bearer test-token", MockCountriesServer.requests().getFirst().authorization());
    }

    @Test
    void patchUpdatesAllAllowedFieldsInSingleRequest() {
        int id = createCustomer("laura.gomez@example.com", "ES");
        MockCountriesServer.reset();

        patchRaw(id, """
                {
                  "email": "nueva.laura@example.com",
                  "address": "Calle Nueva 99",
                  "phone": "+34 600 111 222",
                  "country": "ca"
                }
                """)
                .statusCode(200)
                .body("email", equalTo("nueva.laura@example.com"))
                .body("address", equalTo("Calle Nueva 99"))
                .body("phone", equalTo("+34 600 111 222"))
                .body("country", equalTo("CA"))
                .body("demonym", equalTo("canadiense"))
                .body("firstName", equalTo("Laura"))
                .body("firstLastName", equalTo("Gómez"));
        assertEquals(1, MockCountriesServer.requestCount());
    }

    @Test
    void patchRejectsAttemptToModifyNamesOrLastNames() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        patchRaw(id, """
                {
                  "firstName": "Otra",
                  "secondName": "Nombre",
                  "firstLastName": "Apellido",
                  "secondLastName": "Nuevo"
                }
                """).statusCode(400)
                .body("status", equalTo(400))
                .body("path", equalTo("/api/v1/customers/" + id));

        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("firstName", equalTo("Laura"))
                .body("secondName", equalTo("Sofía"))
                .body("firstLastName", equalTo("Gómez"))
                .body("secondLastName", equalTo("Pérez"));
    }

    @Test
    void patchRejectsEmptyObject() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        patchRaw(id, "{}").statusCode(400)
                .body("status", equalTo(400))
                .body("error", equalTo("VALIDATION_ERROR"))
                .body("message", equalTo("Request validation failed"))
                .body("path", equalTo("/api/v1/customers/" + id));
    }

    @Test
    void patchRejectsExplicitNullAndLeavesCustomerUnchanged() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        patchRaw(id, "{\"phone\":\"+34 600 000 000\",\"address\":null}")
                .statusCode(400)
                .body("error", equalTo("VALIDATION_ERROR"))
                .body("details.field", hasItem("address"));

        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("phone", equalTo("+34 612 345 678"))
                .body("address", equalTo("Calle Mayor 12, Madrid"));
    }

    @Test
    void patchRejectsBlankFieldAndLeavesCustomerUnchanged() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        patchRaw(id, "{\"address\":\"   \"}")
                .statusCode(400)
                .body("error", equalTo("VALIDATION_ERROR"))
                .body("details.field", hasItem("address"));

        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("address", equalTo("Calle Mayor 12, Madrid"));
    }

    @Test
    void patchRejectsInvalidEmailFormat() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        patchRaw(id, "{\"email\":\"correo-invalido\"}")
                .statusCode(400)
                .body("error", equalTo("VALIDATION_ERROR"))
                .body("details.field", hasItem("email"));

        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("email", equalTo("laura.gomez@example.com"));
    }

    @Test
    void patchRejectsInvalidCountryFormat() {
        int id = createCustomer("laura.gomez@example.com", "ES");
        MockCountriesServer.reset();

        patchRaw(id, "{\"country\":\"ESP\",\"email\":\"cambio@example.com\"}")
                .statusCode(400)
                .body("error", equalTo("VALIDATION_ERROR"))
                .body("details.field", hasItem("country"));

        assertEquals(0, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("country", equalTo("ES"))
                .body("email", equalTo("laura.gomez@example.com"));
    }

    @Test
    void patchRejectsDuplicateEmailAndKeepsOriginalValue() {
        createCustomer("first@example.com", "ES");
        int secondId = createCustomer("second@example.com", "CA");

        patchRaw(secondId, "{\"email\":\"FIRST@example.com\"}")
                .statusCode(409)
                .body("error", equalTo("EMAIL_ALREADY_EXISTS"))
                .body("path", equalTo("/api/v1/customers/" + secondId));

        given().when().get("/api/v1/customers/{id}", secondId)
                .then().statusCode(200)
                .body("email", equalTo("second@example.com"));
    }

    @Test
    void patchReturns404ForUnknownCustomer() {
        assertError(patchRaw(999999, "{\"phone\":\"+1 809 555 0100\"}"),
                404, "CUSTOMER_NOT_FOUND", "/api/v1/customers/999999");
    }

    @Test
    void deleteExistingCustomerReturns204AndRemovesIt() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        given().when().delete("/api/v1/customers/{id}", id)
                .then().statusCode(204)
                .body(emptyOrNullString());

        assertError(given().when().get("/api/v1/customers/{id}", id).then(),
                404, "CUSTOMER_NOT_FOUND", "/api/v1/customers/" + id);
        given().when().get("/api/v1/customers").then().body("$", hasSize(0));
    }

    @Test
    void deleteUnknownCustomerReturns404() {
        assertError(given().when().delete("/api/v1/customers/{id}", 999999).then(),
                404, "CUSTOMER_NOT_FOUND", "/api/v1/customers/999999");
    }

    @Test
    void rejectsBlankOptionalFieldsByStoringNull() {
        String body = """
                {
                  "firstName": "Marta",
                  "secondName": "   ",
                  "firstLastName": "López",
                  "secondLastName": "",
                  "email": "marta.lopez@example.com",
                  "address": "Calle 5",
                  "phone": "+34 600 000 001",
                  "country": "ES"
                }
                """;

        postRaw(body).statusCode(201)
                .body("secondName", nullValue())
                .body("secondLastName", nullValue());
    }

    @Test
    void providerRetriesOnceAfterServerErrorAndCreatesCustomer() {
        AtomicInteger attempts = new AtomicInteger();
        MockCountriesServer.setResponder(request -> attempts.getAndIncrement() == 0
                ? MockResponse.error(500, "server.error", "Internal error")
                : MockResponse.ok("CA", "canadiense"));

        postRaw(validCustomerJson("retry@example.com", "CA"))
                .statusCode(201)
                .body("demonym", equalTo("canadiense"));
        assertEquals(2, MockCountriesServer.requestCount());
    }

    @Test
    void exposesOpenApiDocumentAndSwaggerUi() {
        given().when().get("/q/openapi")
                .then().statusCode(200)
                .body(containsString("/api/v1/customers"))
                .body(containsString("CustomerCreateRequest"))
                .body(containsString("CustomerResponse"));

        given().when().get("/q/swagger-ui")
                .then().statusCode(200)
                .body(containsString("swagger-ui"))
                .body(containsString("../openapi"));
    }

    @Test
    void customerListEmptyAfterDeleteAndFilterShowsNoResults() {
        int id = createCustomer("single@example.com", "ES");
        given().when().delete("/api/v1/customers/{id}", id).then().statusCode(204);

        given().queryParam("country", "ES").when().get("/api/v1/customers")
                .then().statusCode(200)
                .body("$", hasSize(0));
    }

    @Test
    void patchReturns400WhenBodyIsMissing() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        given().contentType(ContentType.JSON)
                .when().patch("/api/v1/customers/{id}", id)
                .then().statusCode(400)
                .body("timestamp", not(emptyOrNullString()))
                .body("status", equalTo(400))
                .body("error", equalTo("MALFORMED_REQUEST"))
                .body("message", equalTo("Request body is required"))
                .body("path", equalTo("/api/v1/customers/" + id));
    }

    @Test
    void patchReturns400ForMalformedJsonBody() {
        int id = createCustomer("laura.gomez@example.com", "ES");

        assertError(patchRaw(id, "{ \"phone\": "), 400, "MALFORMED_REQUEST", "/api/v1/customers/" + id);

        given().when().get("/api/v1/customers/{id}", id)
                .then().statusCode(200)
                .body("phone", equalTo("+34 612 345 678"));
    }

    @Test
    void rejectsUnsupportedContentTypeWithJsonError() {
        given().contentType(ContentType.TEXT)
                .body("plain text body")
                .when().post("/api/v1/customers")
                .then().statusCode(415)
                .body("timestamp", not(emptyOrNullString()))
                .body("status", equalTo(415))
                .body("error", equalTo("UNSUPPORTED_MEDIA_TYPE"))
                .body("path", equalTo("/api/v1/customers"));
    }

    @Test
    void returns404JsonErrorForNonNumericCustomerId() {
        given().when().get("/api/v1/customers/not-a-number")
                .then().statusCode(404)
                .body("timestamp", not(emptyOrNullString()))
                .body("status", equalTo(404))
                .body("error", equalTo("NOT_FOUND"))
                .body("path", equalTo("/api/v1/customers/not-a-number"));
    }
}
