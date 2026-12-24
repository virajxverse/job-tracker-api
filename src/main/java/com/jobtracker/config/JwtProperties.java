package com.jobtracker.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.jwt")
public record JwtProperties(String secret, Duration ttl) {

    public static final String ISSUER = "job-tracker-api";

    /** HS256 needs a key of at least 256 bits. Fail at startup rather than at the first login. */
    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("Set JWT_SECRET to a random value of at least 32 bytes");
        }
    }
}
