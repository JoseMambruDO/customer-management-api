package com.challenge.customers.config;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.openapi.annotations.OpenAPIDefinition;
import org.eclipse.microprofile.openapi.annotations.info.Info;
import org.eclipse.microprofile.openapi.annotations.servers.Server;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@ApplicationScoped
@OpenAPIDefinition(
        info = @Info(
                title = "Customer Management API",
                version = "1.0.0",
                description = "REST API to create, query, filter, update and delete customers. "
                        + "The demonym is resolved through Countries API v5, preferring Spanish and falling back to English."),
        tags = @Tag(name = "Customers", description = "Customer management operations"),
        servers = @Server(url = "http://localhost:8080", description = "Local server")
)
public class OpenApiConfig {
}
