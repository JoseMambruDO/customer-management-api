package com.challenge.customers.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.challenge.customers.client.CountriesApiClient;
import com.challenge.customers.client.dto.CountriesApiResponse;
import com.challenge.customers.client.dto.CountriesApiResponse.CountryObject;
import com.challenge.customers.client.dto.CountriesApiResponse.Data;
import com.challenge.customers.client.dto.CountriesApiResponse.DemonymForms;
import com.challenge.customers.client.dto.CountriesApiResponse.Demonyms;
import com.challenge.customers.config.CountriesApiConfig;
import com.challenge.customers.exception.CountryDemonymNotFoundException;
import com.challenge.customers.exception.CountryProviderException;
import com.challenge.customers.exception.CountryProviderException.FailureType;
import com.challenge.customers.exception.InvalidCountryException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.core.Response;
import java.net.ConnectException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CountryDemonymServiceTest {

    @Mock
    CountriesApiClient client;

    @Mock
    CountriesApiConfig config;

    CountryDemonymService service;

    @BeforeEach
    void setUp() {
        when(config.token()).thenReturn("test-token");
        org.mockito.Mockito.lenient().when(config.retryDelay()).thenReturn(Duration.ofMillis(1));
        service = new CountryDemonymService(client, config);
    }

    private static CountriesApiResponse responseWithDemonyms(String spanishMasculine, String englishMasculine) {
        DemonymForms spanish = spanishMasculine == null ? null : new DemonymForms(spanishMasculine);
        DemonymForms english = englishMasculine == null ? null : new DemonymForms(englishMasculine);
        return new CountriesApiResponse(new Data(List.of(
                new CountryObject(new Demonyms(spanish, english)))));
    }

    @Test
    void prefersMasculineSpanishDemonymWhenBothTranslationsExist() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenReturn(Response.ok(responseWithDemonyms("canadiense", "Canadian")).build());

        assertEquals("canadiense", service.findDemonym("CA"));
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void normalizesCountryCodeAndTrimsDemonym() {
        when(client.findByAlpha2Code("ES", "Bearer test-token"))
                .thenReturn(Response.ok(responseWithDemonyms("  español  ", "Spaniard")).build());

        assertEquals("español", service.findDemonym(" es "));
        verify(client).findByAlpha2Code("ES", "Bearer test-token");
    }

    @Test
    void throwsInvalidCountryWhenProviderReturnsEmptyObjects() {
        when(client.findByAlpha2Code("ZZ", "Bearer test-token"))
                .thenReturn(Response.ok(new CountriesApiResponse(new Data(List.of()))).build());

        assertThrows(InvalidCountryException.class, () -> service.findDemonym("ZZ"));
        verify(client, times(1)).findByAlpha2Code("ZZ", "Bearer test-token");
    }

    @Test
    void throwsInvalidCountryWhenResponseHasNoData() {
        when(client.findByAlpha2Code("ZZ", "Bearer test-token"))
                .thenReturn(Response.ok(new CountriesApiResponse(null)).build());

        assertThrows(InvalidCountryException.class, () -> service.findDemonym("ZZ"));
    }

    @Test
    void fallsBackToEnglishMasculineDemonymWhenSpanishIsMissing() {
        when(client.findByAlpha2Code("DO", "Bearer test-token"))
                .thenReturn(Response.ok(responseWithDemonyms(null, "Dominican")).build());

        assertEquals("Dominican", service.findDemonym("DO"));
        verify(client, times(1)).findByAlpha2Code("DO", "Bearer test-token");
    }

    @Test
    void fallsBackToEnglishDemonymWhenSpanishMasculineIsBlank() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenReturn(Response.ok(responseWithDemonyms("   ", "  Canadian  ")).build());

        assertEquals("Canadian", service.findDemonym("CA"));
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void fallsBackToEnglishWhenSpanishObjectExistsWithoutMasculine() {
        CountriesApiResponse body = new CountriesApiResponse(new Data(List.of(
                new CountryObject(new Demonyms(new DemonymForms(null), new DemonymForms(" Spaniard "))))));
        when(client.findByAlpha2Code("ES", "Bearer test-token")).thenReturn(Response.ok(body).build());

        assertEquals("Spaniard", service.findDemonym("ES"));
        verify(client, times(1)).findByAlpha2Code("ES", "Bearer test-token");
    }

    @Test
    void throwsDemonymNotFoundWhenSpanishAndEnglishAreMissing() {
        CountriesApiResponse body = new CountriesApiResponse(new Data(List.of(
                new CountryObject(new Demonyms(null, null)))));
        when(client.findByAlpha2Code("CA", "Bearer test-token")).thenReturn(Response.ok(body).build());

        assertThrows(CountryDemonymNotFoundException.class, () -> service.findDemonym("CA"));
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void throwsDemonymNotFoundWhenSpanishAndEnglishMasculineAreBlank() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenReturn(Response.ok(responseWithDemonyms("   ", "   ")).build());

        assertThrows(CountryDemonymNotFoundException.class, () -> service.findDemonym("CA"));
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void doesNotRetryAuthenticationFailure() {
        when(client.findByAlpha2Code("CA", "Bearer test-token")).thenReturn(Response.status(401).build());

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.AUTHENTICATION, exception.getFailureType());
        assertFalse(exception.isTransient());
        assertEquals(401, exception.getHttpStatus());
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void doesNotRetryForbiddenOrQuotaExhaustedResponse() {
        when(client.findByAlpha2Code("CA", "Bearer test-token")).thenReturn(Response.status(403).build());

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.ACCESS_RESTRICTED, exception.getFailureType());
        assertFalse(exception.isTransient());
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void mapsProviderNotFoundToInvalidCountryWithoutRetrying() {
        when(client.findByAlpha2Code("ZZ", "Bearer test-token")).thenReturn(Response.status(404).build());

        assertThrows(InvalidCountryException.class, () -> service.findDemonym("ZZ"));
        verify(client, times(1)).findByAlpha2Code("ZZ", "Bearer test-token");
    }

    @Test
    void doesNotRetryRateLimitResponse() {
        when(client.findByAlpha2Code("CA", "Bearer test-token")).thenReturn(Response.status(429).build());

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.RATE_LIMITED, exception.getFailureType());
        assertFalse(exception.isTransient());
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void mapsUnexpectedProviderStatusToNonTransientFailure() {
        when(client.findByAlpha2Code("CA", "Bearer test-token")).thenReturn(Response.status(400).build());

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.UNEXPECTED_STATUS, exception.getFailureType());
        assertFalse(exception.isTransient());
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void retriesOnceOnServerErrorAndSucceedsOnSecondAttempt() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenReturn(Response.status(500).build(), Response.ok(responseWithDemonyms("canadiense", "Canadian")).build());

        assertEquals("canadiense", service.findDemonym("CA"));
        verify(client, times(2)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void failsAfterSecondServerError() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenReturn(Response.status(503).build(), Response.status(503).build());

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.SERVER_ERROR, exception.getFailureType());
        assertTrue(exception.isTransient());
        verify(client, times(2)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void retriesOnceAfterConnectionFailureAndSucceeds() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenThrow(new ProcessingException(new ConnectException("connection refused")))
                .thenReturn(Response.ok(responseWithDemonyms("canadiense", "Canadian")).build());

        assertEquals("canadiense", service.findDemonym("CA"));
        verify(client, times(2)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void classifiesTimeoutAndFailsAfterTwoAttempts() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenThrow(new ProcessingException(new TimeoutException("read timed out")));

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.TIMEOUT, exception.getFailureType());
        assertTrue(exception.isTransient());
        verify(client, times(2)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void classifiesConnectionErrorAndFailsAfterTwoAttempts() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenThrow(new ProcessingException(new ConnectException("connection refused")));

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.COMMUNICATION_ERROR, exception.getFailureType());
        assertTrue(exception.isTransient());
        verify(client, times(2)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void classifiesUnreadableBodyAsInvalidResponseWithoutRetry() {
        when(client.findByAlpha2Code("CA", "Bearer test-token"))
                .thenReturn(Response.ok("not-a-country-payload").build());

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.INVALID_RESPONSE, exception.getFailureType());
        assertFalse(exception.isTransient());
        verify(client, times(1)).findByAlpha2Code("CA", "Bearer test-token");
    }

    @Test
    void rejectsMissingTokenWithoutCallingProvider() {
        when(config.token()).thenReturn("   ");

        CountryProviderException exception = assertThrows(CountryProviderException.class,
                () -> service.findDemonym("CA"));

        assertEquals(FailureType.AUTHENTICATION, exception.getFailureType());
        assertFalse(exception.isTransient());
        verifyNoInteractions(client);
    }

    @Test
    void doesNotCallProviderWhenTokenIsNull() {
        when(config.token()).thenReturn(null);

        assertThrows(CountryProviderException.class, () -> service.findDemonym("CA"));
        verify(client, never()).findByAlpha2Code(anyString(), anyString());
    }
}
