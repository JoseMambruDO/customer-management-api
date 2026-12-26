package com.challenge.customers.persistence;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.challenge.customers.support.MockCountriesServer;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Verifies Flyway-owned schema, PostgreSQL integrity constraints and
 * transactional consistency using the isolated PostgreSQL started by Quarkus
 * Dev Services.
 */
@QuarkusTest
@QuarkusTestResource(MockCountriesServer.class)
class CustomerPersistenceIntegrationTest {

    private static final String INSERT_SQL = """
            INSERT INTO customers
                (first_name, second_name, first_last_name, second_last_name,
                 email, address, phone, country, demonym)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    @Inject
    AgroalDataSource dataSource;

    @TestHTTPResource("/api/v1/customers")
    URL customersUrl;

    @BeforeEach
    void cleanState() throws SQLException {
        MockCountriesServer.reset();
        executeUpdate("DELETE FROM customers");
    }

    private static String customerJson(String email, String country) {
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
                .body(customerJson(email, country))
                .when().post("/api/v1/customers")
                .then().statusCode(201)
                .extract().path("id");
    }

    private static Map<String, Object> validRow() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("first_name", "Ana");
        row.put("second_name", "María");
        row.put("first_last_name", "Pérez");
        row.put("second_last_name", "Santos");
        row.put("email", "ana.perez@example.com");
        row.put("address", "Calle Duarte 10");
        row.put("phone", "+1 809 555 0100");
        row.put("country", "DO");
        row.put("demonym", "dominicano");
        return row;
    }

    private static Map<String, Object> overrides(Object... pairs) {
        Map<String, Object> overrides = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            overrides.put((String) pairs[i], pairs[i + 1]);
        }
        return overrides;
    }

    private void insertRow(Map<String, Object> overrides) throws SQLException {
        Map<String, Object> row = validRow();
        row.putAll(overrides);
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
            int index = 1;
            for (Object value : row.values()) {
                if (value == null) {
                    statement.setNull(index, Types.VARCHAR);
                } else {
                    statement.setObject(index, value);
                }
                index++;
            }
            statement.executeUpdate();
        }
    }

    private void executeUpdate(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private int customerCount() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM customers")) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }

    static Stream<Arguments> oversizedValues() {
        return Stream.of(
                Arguments.of("first_name", "a".repeat(101)),
                Arguments.of("second_name", "b".repeat(101)),
                Arguments.of("first_last_name", "c".repeat(101)),
                Arguments.of("second_last_name", "d".repeat(101)),
                Arguments.of("email", "e".repeat(255)),
                Arguments.of("address", "f".repeat(256)),
                Arguments.of("phone", "1".repeat(31)),
                Arguments.of("country", "ESP"),
                Arguments.of("demonym", "g".repeat(101)));
    }

    @Test
    void flywayMigrationCreatesCustomersTableAndConstraints() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            try (ResultSet history = statement.executeQuery(
                    "SELECT version, description, success FROM flyway_schema_history WHERE version = '1'")) {
                assertTrue(history.next(), "Expected Flyway migration version 1");
                assertEquals("1", history.getString("version"));
                assertEquals("create customers table", history.getString("description"));
                assertTrue(history.getBoolean("success"));
                assertFalse(history.next());
            }

            Map<String, String> nullableByColumn = new LinkedHashMap<>();
            Map<String, Integer> lengthByColumn = new LinkedHashMap<>();
            try (ResultSet columns = statement.executeQuery("""
                    SELECT column_name, is_nullable, character_maximum_length
                    FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = 'customers'
                    """)) {
                while (columns.next()) {
                    nullableByColumn.put(columns.getString("column_name"), columns.getString("is_nullable"));
                    lengthByColumn.put(columns.getString("column_name"),
                            columns.getObject("character_maximum_length") == null
                                    ? null : columns.getInt("character_maximum_length"));
                }
            }
            assertEquals(List.of("id", "first_name", "second_name", "first_last_name", "second_last_name",
                            "email", "address", "phone", "country", "demonym"),
                    List.copyOf(nullableByColumn.keySet()));
            assertEquals("NO", nullableByColumn.get("id"));
            assertEquals("NO", nullableByColumn.get("first_name"));
            assertEquals("YES", nullableByColumn.get("second_name"));
            assertEquals("NO", nullableByColumn.get("first_last_name"));
            assertEquals("YES", nullableByColumn.get("second_last_name"));
            assertEquals("NO", nullableByColumn.get("email"));
            assertEquals("NO", nullableByColumn.get("address"));
            assertEquals("NO", nullableByColumn.get("phone"));
            assertEquals("NO", nullableByColumn.get("country"));
            assertEquals("NO", nullableByColumn.get("demonym"));
            assertEquals(100, lengthByColumn.get("first_name"));
            assertEquals(100, lengthByColumn.get("second_name"));
            assertEquals(100, lengthByColumn.get("first_last_name"));
            assertEquals(100, lengthByColumn.get("second_last_name"));
            assertEquals(254, lengthByColumn.get("email"));
            assertEquals(255, lengthByColumn.get("address"));
            assertEquals(30, lengthByColumn.get("phone"));
            assertEquals(2, lengthByColumn.get("country"));
            assertEquals(100, lengthByColumn.get("demonym"));

            Map<String, String> constraints = new LinkedHashMap<>();
            try (ResultSet rows = statement.executeQuery("""
                    SELECT conname, contype FROM pg_constraint
                    WHERE conrelid = 'customers'::regclass
                    """)) {
                while (rows.next()) {
                    constraints.put(rows.getString("conname"), rows.getString("contype"));
                }
            }
            assertEquals("p", constraints.get("customers_pkey"));
            assertEquals("u", constraints.get("uk_customers_email"));
            assertEquals("c", constraints.get("ck_customers_first_name_not_blank"));
            assertEquals("c", constraints.get("ck_customers_first_last_name_not_blank"));
            assertEquals("c", constraints.get("ck_customers_email_not_blank"));
            assertEquals("c", constraints.get("ck_customers_address_not_blank"));
            assertEquals("c", constraints.get("ck_customers_phone_not_blank"));
            assertEquals("c", constraints.get("ck_customers_demonym_not_blank"));
            assertEquals("c", constraints.get("ck_customers_country_format"));
        }
    }

    @Test
    void persistsAllCustomerFieldsNormalizedWithDemonym() throws SQLException {
        int id = createCustomer("  LAURA.GOMEZ@Example.COM  ", " es ");

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT first_name, second_name, first_last_name, second_last_name,
                            email, address, phone, country, demonym
                     FROM customers WHERE id = ?
                     """)) {
            statement.setInt(1, id);
            try (ResultSet row = statement.executeQuery()) {
                assertTrue(row.next());
                assertEquals("Laura", row.getString("first_name"));
                assertEquals("Sofía", row.getString("second_name"));
                assertEquals("Gómez", row.getString("first_last_name"));
                assertEquals("Pérez", row.getString("second_last_name"));
                assertEquals("laura.gomez@example.com", row.getString("email"));
                assertEquals("Calle Mayor 12, Madrid", row.getString("address"));
                assertEquals("+34 612 345 678", row.getString("phone"));
                assertEquals("ES", row.getString("country"));
                assertEquals("español", row.getString("demonym"));
            }
        }
    }

    @Test
    void optionalNameColumnsAcceptNullValues() throws SQLException {
        insertRow(overrides("second_name", null, "second_last_name", null));

        assertEquals(1, customerCount());
    }

    @Test
    void databaseRejectsDuplicateEmailConstraint() throws SQLException {
        insertRow(Map.of());
        executeUpdate("DELETE FROM customers WHERE email <> 'ana.perez@example.com'");

        SQLException exception = assertThrows(SQLException.class, () -> insertRow(Map.of()));

        assertEquals("23505", exception.getSQLState());
        assertTrue(exception.getMessage().contains("uk_customers_email"));
        assertEquals(1, customerCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"first_name", "first_last_name", "email", "address", "phone", "country", "demonym"})
    void databaseRejectsNullInRequiredColumns(String column) throws SQLException {
        SQLException exception = assertThrows(SQLException.class,
                () -> insertRow(overrides(column, null)));

        assertEquals("23502", exception.getSQLState());
        assertEquals(0, customerCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"first_name", "first_last_name", "email", "address", "phone", "demonym"})
    void databaseRejectsWhitespaceOnlyRequiredTextColumns(String column) throws SQLException {
        SQLException exception = assertThrows(SQLException.class,
                () -> insertRow(overrides(column, "   ")));

        assertEquals("23514", exception.getSQLState());
        assertEquals(0, customerCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "e", "es", "E1", "1A", " E", "E ", "é"})
    void databaseRejectsCountryCodesNotMatchingUppercaseAlpha2Format(String country) throws SQLException {
        SQLException exception = assertThrows(SQLException.class,
                () -> insertRow(overrides("country", country)));

        assertEquals("23514", exception.getSQLState());
        assertTrue(exception.getMessage().contains("ck_customers_country_format"));
        assertEquals(0, customerCount());
    }

    @ParameterizedTest
    @MethodSource("oversizedValues")
    void databaseRejectsValuesExceedingColumnLengths(String column, String oversizedValue) throws SQLException {
        SQLException exception = assertThrows(SQLException.class,
                () -> insertRow(overrides(column, oversizedValue)));

        assertEquals("22001", exception.getSQLState());
        assertEquals(0, customerCount());
    }

    @Test
    void concurrentCreatesWithSameEmailPersistExactlyOneCustomer() throws Exception {
        int concurrency = 4;
        String email = "concurrent@example.com";
        String[] countries = {"CA", "US", "ES", "MX"};
        ExecutorService executor = Executors.newFixedThreadPool(concurrency);
        CountDownLatch ready = new CountDownLatch(concurrency);
        CountDownLatch start = new CountDownLatch(1);
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        URI uri = customersUrl.toURI();
        List<Future<HttpResponse<String>>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < concurrency; i++) {
                String body = customerJson(email, countries[i]);
                Callable<HttpResponse<String>> task = () -> {
                    ready.countDown();
                    start.await();
                    HttpRequest request = HttpRequest.newBuilder(uri)
                            .timeout(Duration.ofSeconds(15))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(body))
                            .build();
                    return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                };
                futures.add(executor.submit(task));
            }

            assertTrue(ready.await(10, TimeUnit.SECONDS), "Concurrent requests did not become ready");
            start.countDown();

            int created = 0;
            int conflicts = 0;
            for (Future<HttpResponse<String>> future : futures) {
                HttpResponse<String> response = future.get(20, TimeUnit.SECONDS);
                if (response.statusCode() == 201) {
                    created++;
                } else if (response.statusCode() == 409) {
                    conflicts++;
                    assertTrue(response.body().contains("EMAIL_ALREADY_EXISTS"),
                            "Unexpected conflict response: " + response.body());
                } else {
                    throw new AssertionError("Unexpected status " + response.statusCode() + ": " + response.body());
                }
            }
            assertEquals(1, created);
            assertEquals(concurrency - 1, conflicts);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        assertEquals(1, customerCount());
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(
                     "SELECT email, country FROM customers WHERE email = 'concurrent@example.com'")) {
            assertTrue(row.next());
            assertEquals(email, row.getString("email"));
            assertNotNull(row.getString("country"));
        }
    }

    @Test
    void patchConflictWithDuplicateEmailRollsBackEveryField() throws SQLException {
        createCustomer("first@example.com", "ES");
        int secondId = createCustomer("second@example.com", "CA");
        MockCountriesServer.reset();

        given()
                .contentType(ContentType.JSON)
                .body("""
                        {"email":"  FIRST@Example.com ","phone":"+1 809 555 0100","country":"MX"}
                        """)
                .when().patch("/api/v1/customers/{id}", secondId)
                .then().statusCode(409)
                .body("error", equalTo("EMAIL_ALREADY_EXISTS"))
                .body("path", equalTo("/api/v1/customers/" + secondId));

        // The provider is queried before the transaction, but the failed transaction
        // must not leave any of the other supplied fields modified.
        assertEquals(1, MockCountriesServer.requestCount());
        given().when().get("/api/v1/customers/{id}", secondId)
                .then().statusCode(200)
                .body("email", equalTo("second@example.com"))
                .body("phone", equalTo("+34 612 345 678"))
                .body("country", equalTo("CA"))
                .body("demonym", equalTo("canadiense"));
    }

    @Test
    void deletingCustomerThroughApiRemovesRowFromDatabase() throws SQLException {
        int id = createCustomer("delete.me@example.com", "ES");
        assertEquals(1, customerCount());

        given().when().delete("/api/v1/customers/{id}", id).then().statusCode(204);

        assertEquals(0, customerCount());
    }
}
