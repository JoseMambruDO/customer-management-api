package com.challenge.customers.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Minimal projection of the Countries API v5 response needed by this service:
 * {@code data.objects[].demonyms.spa.m} (preferred) and
 * {@code data.objects[].demonyms.eng.m} (fallback). Unknown fields are ignored
 * because the provider returns a much larger payload.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CountriesApiResponse(Data data) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(List<CountryObject> objects) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CountryObject(Demonyms demonyms) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Demonyms(DemonymForms spa, DemonymForms eng) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DemonymForms(String m) {
    }
}
