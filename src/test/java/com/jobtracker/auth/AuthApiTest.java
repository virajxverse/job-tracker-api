package com.jobtracker.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobtracker.ApiTestSupport;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.ResultActions;

class AuthApiTest extends ApiTestSupport {

    @Autowired
    private JwtEncoder encoder;

    @Test
    void registerCreatesAccountWithoutEchoingThePassword() throws Exception {
        String email = newEmail();

        send("/api/auth/register", credentials(email, PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registerTwiceWithSameEmailIsAConflict() throws Exception {
        String body = credentials(newEmail(), PASSWORD);
        send("/api/auth/register", body).andExpect(status().isCreated());

        send("/api/auth/register", body).andExpect(status().isConflict());
    }

    @Test
    void registerReportsEveryInvalidField() throws Exception {
        send("/api/auth/register", credentials("not-an-email", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void registerRejectsPasswordLongerThanBcryptCanRead() throws Exception {
        // 40 characters, but 80 bytes in UTF-8
        send("/api/auth/register", credentials(newEmail(), "é".repeat(40)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginReturnsBearerToken() throws Exception {
        String body = credentials(newEmail(), PASSWORD);
        send("/api/auth/register", body);

        send("/api/auth/login", body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600));
    }

    @Test
    void loginWithWrongPasswordIsUnauthorized() throws Exception {
        String email = newEmail();
        send("/api/auth/register", credentials(email, PASSWORD));

        send("/api/auth/login", credentials(email, "wrong-password"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginWithOverlongPasswordIsUnauthorizedNotAServerError() throws Exception {
        String email = newEmail();
        send("/api/auth/register", credentials(email, PASSWORD));

        send("/api/auth/login", credentials(email, "x".repeat(200)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointNeedsAToken() throws Exception {
        mvc.perform(get("/api/applications")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsATamperedToken() throws Exception {
        String token = bearerTokenForNewUser();
        String tampered = token.substring(0, token.length() - 4) + (token.endsWith("AAAA") ? "BBBB" : "AAAA");

        mvc.perform(get("/api/applications").header("Authorization", tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsAnExpiredToken() throws Exception {
        Instant anHourAgo = Instant.now().minus(Duration.ofHours(1));

        mvc.perform(get("/api/applications").header("Authorization", signed("job-tracker-api", anHourAgo)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsATokenFromAnotherIssuer() throws Exception {
        mvc.perform(get("/api/applications").header("Authorization", signed("someone-else", Instant.now())))
                .andExpect(status().isUnauthorized());
    }

    /** A token signed with the real key that lives for five minutes from {@code issuedAt}. */
    private String signed(String issuer, Instant issuedAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("1")
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(Duration.ofMinutes(5)))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private ResultActions send(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
