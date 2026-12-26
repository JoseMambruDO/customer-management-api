package com.challenge.customers.service;

import com.challenge.customers.client.CountriesApiClient;
import com.challenge.customers.client.dto.CountriesApiResponse;
import com.challenge.customers.config.CountriesApiConfig;
import com.challenge.customers.exception.CountryDemonymNotFoundException;
import com.challenge.customers.exception.CountryProviderException;
import com.challenge.customers.exception.CountryProviderException.FailureType;
import com.challenge.customers.exception.InvalidCountryException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

/**
 * Resolves a country's demonym through Countries API v5, preferring the Spanish
 * masculine form and falling back to the English masculine form when Spanish is
 * absent or blank. Only connection errors, timeouts and HTTP 5xx are retried,
 * at most once.
 */
@ApplicationScoped
public class CountryDemonymService {

    static final int MAX_ATTEMPTS = 2;

    private static final Logger LOG = Logger.getLogger(CountryDemonymService.class);

    private final CountriesApiClient countriesApiClient;
    private final CountriesApiConfig config;

    public CountryDemonymService(@RestClient CountriesApiClient countriesApiClient, CountriesApiConfig config) {
        this.countriesApiClient = countriesApiClient;
        this.config = config;
    }

    public String findDemonym(String countryCode) {
        String normalizedCode = countryCode == null ? "" : countryCode.strip().toUpperCase(Locale.ROOT);
        String token = config.token() == null ? "" : config.token().strip();
        if (token.isEmpty()) {
            throw failure(FailureType.AUTHENTICATION, normalizedCode, null, false,
                    "Countries API token is not configured");
        }

        String authorization = "Bearer " + token;
        CountryProviderException lastFailure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return requestDemonym(normalizedCode, authorization);
            } catch (CountryProviderException failure) {
                lastFailure = failure;
                if (!failure.isTransient() || attempt == MAX_ATTEMPTS) {
                    throw failure;
                }
                LOG.warnf("Countries API transient failure %s for country %s; retrying once",
                        failure.getFailureType(), normalizedCode);
                waitBeforeRetry(normalizedCode, failure);
            }
        }
        throw lastFailure;
    }

    private String requestDemonym(String countryCode, String authorization) {
        Response response;
        try {
            response = countriesApiClient.findByAlpha2Code(countryCode, authorization);
        } catch (ProcessingException exception) {
            throw communicationFailure(exception, countryCode);
        } catch (WebApplicationException exception) {
            int status = exception.getResponse() == null ? -1 : exception.getResponse().getStatus();
            if (status >= 400) {
                throwFromStatus(status, countryCode);
            }
            throw communicationFailure(exception, countryCode);
        }

        try {
            int status = response.getStatus();
            if (status != 200) {
                throwFromStatus(status, countryCode);
            }
            CountriesApiResponse body;
            try {
                body = response.readEntity(CountriesApiResponse.class);
            } catch (RuntimeException exception) {
                throw failure(FailureType.INVALID_RESPONSE, countryCode, status, false,
                        "Countries API returned an unreadable response for country " + countryCode, exception);
            }
            return extractDemonym(body, countryCode, status);
        } finally {
            response.close();
        }
    }

    private String extractDemonym(CountriesApiResponse body, String countryCode, int status) {
        List<CountriesApiResponse.CountryObject> objects = body == null || body.data() == null
                ? null : body.data().objects();
        if (objects == null || objects.isEmpty() || objects.getFirst() == null) {
            throw new InvalidCountryException(countryCode);
        }

        CountriesApiResponse.Demonyms demonyms = objects.getFirst().demonyms();
        String spanish = masculineForm(demonyms == null ? null : demonyms.spa());
        if (!spanish.isEmpty()) {
            return spanish;
        }
        String english = masculineForm(demonyms == null ? null : demonyms.eng());
        if (!english.isEmpty()) {
            LOG.debugf("Spanish demonym is unavailable for country %s; using English demonym", countryCode);
            return english;
        }
        throw new CountryDemonymNotFoundException(countryCode);
    }

    private String masculineForm(CountriesApiResponse.DemonymForms forms) {
        return forms == null || forms.m() == null ? "" : forms.m().strip();
    }

    private void throwFromStatus(int status, String countryCode) {
        switch (status) {
            case 401 -> throw failure(FailureType.AUTHENTICATION, countryCode, status, false,
                    "Countries API rejected the configured credentials");
            case 403 -> throw failure(FailureType.ACCESS_RESTRICTED, countryCode, status, false,
                    "Countries API access is restricted or the quota is exhausted");
            case 404 -> throw new InvalidCountryException(countryCode);
            case 429 -> throw failure(FailureType.RATE_LIMITED, countryCode, status, false,
                    "Countries API rate limit was exceeded");
            default -> {
                if (status >= 500) {
                    throw failure(FailureType.SERVER_ERROR, countryCode, status, true,
                            "Countries API responded with server error " + status);
                }
                throw failure(FailureType.UNEXPECTED_STATUS, countryCode, status, false,
                        "Countries API responded with unexpected status " + status);
            }
        }
    }

    private CountryProviderException communicationFailure(Throwable exception, String countryCode) {
        boolean timeout = hasTimeoutCause(exception);
        FailureType type = timeout ? FailureType.TIMEOUT : FailureType.COMMUNICATION_ERROR;
        return failure(type, countryCode, null, true,
                timeout ? "Countries API request timed out" : "Countries API could not be reached", exception);
    }

    private boolean hasTimeoutCause(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof TimeoutException
                    || current.getClass().getSimpleName().contains("Timeout")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void waitBeforeRetry(String countryCode, CountryProviderException previousFailure) {
        try {
            Thread.sleep(config.retryDelay().toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw failure(FailureType.COMMUNICATION_ERROR, countryCode, null, false,
                    "Interrupted while waiting to retry Countries API call", exception);
        }
    }

    private CountryProviderException failure(FailureType type, String countryCode, Integer status,
                                             boolean transientFailure, String message) {
        return new CountryProviderException(type, countryCode, status, transientFailure, message);
    }

    private CountryProviderException failure(FailureType type, String countryCode, Integer status,
                                             boolean transientFailure, String message, Throwable cause) {
        return new CountryProviderException(type, countryCode, status, transientFailure, message, cause);
    }
}
