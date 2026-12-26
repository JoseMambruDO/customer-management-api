package com.challenge.customers.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.time.Duration;

@ConfigMapping(prefix = "countries.api")
public interface CountriesApiConfig {

    /**
     * Bearer token for Countries API v5. Sourced from COUNTRIES_API_TOKEN and
     * never logged. An empty value means the provider cannot be called.
     */
    @WithDefault("")
    String token();

    @WithDefault("250ms")
    Duration retryDelay();
}
