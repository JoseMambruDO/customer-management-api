package com.challenge.customers.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Real local HTTP server used to simulate Countries API v5 in tests.
 * Tests never depend on the public provider.
 */
public class MockCountriesServer implements QuarkusTestResourceLifecycleManager {

    public static final String TOKEN = "test-token";
    private static final Pattern COUNTRY_PATH = Pattern.compile("^/countries/v5/codes\\.alpha_2/([A-Za-z]{2})$");
    private static final Map<String, String> DEMONYMS = Map.of(
            "CA", "canadiense",
            "US", "estadounidense",
            "ES", "español",
            "MX", "mexicano",
            "DO", "dominicano",
            "FR", "francés",
            "DE", "alemán");

    public record RecordedRequest(String method, String path, String query, String authorization, String body) {
    }

    public record MockResponse(int status, String body, long delayMillis, boolean dropConnection) {

        public static MockResponse json(int status, String body) {
            return new MockResponse(status, body, 0, false);
        }

        public static MockResponse ok(String alpha2, String demonym) {
            return json(200, successBody(alpha2, demonym, demonym));
        }

        public static MockResponse okWithSpanishDemonym(String alpha2, String masculine, String feminine) {
            return json(200, successBody(alpha2, masculine, feminine));
        }

        public static MockResponse okEmptyObjects() {
            return json(200, """
                    {"data":{"objects":[],"meta":{"total":0,"count":0,"limit":25,"offset":0,"more":false}}}
                    """);
        }

        public static MockResponse okWithEnglishFallbackDemonym(String alpha2, String masculine) {
            return json(200, """
                    {"data":{"objects":[{"names":{"common":"Testland"},"codes":{"alpha_2":"%s"},
                    "demonyms":{"eng":{"m":"%s","f":"%s"}}}],
                    "meta":{"total":1,"count":1,"limit":25,"offset":0,"more":false}}}
                    """.formatted(alpha2, masculine, masculine));
        }

        public static MockResponse okDominicanRepublicWithoutSpanishDemonym() {
            return json(200, """
                    {"data":{"objects":[{"names":{"common":"Dominican Republic","official":"Dominican Republic"},
                    "codes":{"alpha_2":"DO","alpha_3":"DOM","ccn3":"214"},"region":"Americas",
                    "demonyms":{"eng":{"f":"Dominican","m":"Dominican"},"fra":{"f":"Dominicaine","m":"Dominicain"}}}],
                    "meta":{"total":1,"count":1,"limit":25,"offset":0,"more":false}}}
                    """);
        }

        public static MockResponse okWithoutSpanishOrEnglishDemonyms(String alpha2) {
            return json(200, """
                    {"data":{"objects":[{"names":{"common":"Testland"},"codes":{"alpha_2":"%s"},
                    "demonyms":{"fra":{"m":"Testlandais","f":"Testlandaise"}}}],
                    "meta":{"total":1,"count":1,"limit":25,"offset":0,"more":false}}}
                    """.formatted(alpha2));
        }

        public static MockResponse okWithBlankSpanishMasculine(String alpha2) {
            return json(200, successBody(alpha2, "   ", "testlandesa"));
        }

        public static MockResponse okWithBlankSpanishAndEnglishMasculine(String alpha2) {
            return json(200, """
                    {"data":{"objects":[{"names":{"common":"Testland"},"codes":{"alpha_2":"%s"},
                    "demonyms":{"spa":{"m":"   ","f":"testlandesa"},"eng":{"m":"   ","f":"Testlander"}}}],
                    "meta":{"total":1,"count":1,"limit":25,"offset":0,"more":false}}}
                    """.formatted(alpha2));
        }

        public static MockResponse error(int status, String code, String message) {
            return json(status, """
                    {"errors":[{"message":"%s","code":"%s"}]}
                    """.formatted(message, code));
        }

        public static MockResponse malformedJson() {
            return json(200, "{not-valid-json");
        }

        public static MockResponse delayed(int status, String body, long delayMillis) {
            return new MockResponse(status, body, delayMillis, false);
        }

        public static MockResponse droppedConnection() {
            return new MockResponse(0, null, 0, true);
        }

        private static String successBody(String alpha2, String masculine, String feminine) {
            return """
                    {
                      "data": {
                        "objects": [
                          {
                            "names": {"common": "Country %s"},
                            "codes": {"alpha_2": "%s", "alpha_3": "TST"},
                            "demonyms": {
                              "spa": {"m": "%s", "f": "%s"},
                              "eng": {"m": "Testlander", "f": "Testlander"}
                            }
                          }
                        ],
                        "meta": {"total": 1, "count": 1, "limit": 25, "offset": 0, "more": false}
                      }
                    }
                    """.formatted(alpha2, alpha2, masculine, feminine);
        }
    }

    @FunctionalInterface
    public interface Responder {
        MockResponse respond(RecordedRequest request);
    }

    private static final List<RecordedRequest> REQUESTS = new CopyOnWriteArrayList<>();
    private static final AtomicReference<Responder> RESPONDER = new AtomicReference<>(defaultResponder());

    private HttpServer server;
    private ExecutorService executor;

    public static void reset() {
        REQUESTS.clear();
        RESPONDER.set(defaultResponder());
    }

    public static void setResponder(Responder responder) {
        RESPONDER.set(responder);
    }

    public static List<RecordedRequest> requests() {
        return List.copyOf(REQUESTS);
    }

    public static int requestCount() {
        return REQUESTS.size();
    }

    private static Responder defaultResponder() {
        return request -> {
            if (!"GET".equals(request.method())) {
                return MockResponse.error(405, "general.method_not_allowed", "Only GET is allowed");
            }
            if (!("Bearer " + TOKEN).equals(request.authorization())) {
                return MockResponse.error(401, "auth.invalid_key", "Missing or invalid API key");
            }
            Matcher matcher = COUNTRY_PATH.matcher(request.path());
            if (!matcher.matches()) {
                return MockResponse.error(404, "general.not_found", "Unknown endpoint");
            }
            String code = matcher.group(1).toUpperCase();
            String demonym = DEMONYMS.get(code);
            if (demonym == null) {
                return MockResponse.error(404, "country.not_found", "Country not found");
            }
            return MockResponse.ok(code, demonym);
        };
    }

    @Override
    public Map<String, String> start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            server.createContext("/", this::handle);
            server.start();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start mock Countries API server", exception);
        }
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/countries/v5";
        return Map.of(
                "quarkus.rest-client.countries-api.url", baseUrl,
                "quarkus.rest-client.countries-api.connect-timeout", "500",
                "quarkus.rest-client.countries-api.read-timeout", "700",
                "countries.api.token", TOKEN,
                "countries.api.retry-delay", "10ms");
    }

    @Override
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
        reset();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        RecordedRequest recorded = new RecordedRequest(
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                exchange.getRequestURI().getRawQuery(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                body);
        REQUESTS.add(recorded);

        MockResponse response;
        try {
            response = RESPONDER.get().respond(recorded);
        } catch (RuntimeException exception) {
            response = MockResponse.error(500, "test.failure", "Mock responder failed");
        }
        if (response == null) {
            response = MockResponse.error(500, "test.failure", "No mock response configured");
        }

        if (response.delayMillis() > 0) {
            try {
                Thread.sleep(response.delayMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
        if (response.dropConnection()) {
            exchange.close();
            return;
        }

        byte[] payload = response.body() == null ? new byte[0] : response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        try {
            exchange.sendResponseHeaders(response.status(), payload.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(payload);
            }
        } catch (IOException ignored) {
            // The client may have already timed out and closed the connection.
        } finally {
            exchange.close();
        }
    }
}
