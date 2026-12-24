package com.jobtracker.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class JwtPropertiesTest {

    @Test
    void rejectsMissingSecret() {
        assertThatThrownBy(() -> new JwtProperties("", Duration.ofMinutes(60)))
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void rejectsSecretTooShortForHs256() {
        assertThatThrownBy(() -> new JwtProperties("a".repeat(31), Duration.ofMinutes(60)))
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void acceptsSecretOf32Bytes() {
        assertThat(new JwtProperties("a".repeat(32), Duration.ofMinutes(60)).secret()).hasSize(32);
    }
}
