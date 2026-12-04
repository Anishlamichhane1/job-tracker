package com.jobtrail.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed view of the "jobtrail.*" settings in application.yml.
 */
@ConfigurationProperties(prefix = "jobtrail")
public record JobTrailProperties(Jwt jwt, Cors cors, int followUpDays, String timeZone) {

    public record Jwt(String secret, long expirationHours) {
    }

    public record Cors(List<String> allowedOrigins) {
    }
}
