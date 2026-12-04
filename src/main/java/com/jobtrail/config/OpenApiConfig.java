package com.jobtrail.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Adds an "Authorize" button to Swagger UI so you can paste a JWT and try protected endpoints.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "JobTrail API", version = "0.1.0",
                description = "Track job applications. Log in via /api/auth/login, then click Authorize and paste the token."),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
