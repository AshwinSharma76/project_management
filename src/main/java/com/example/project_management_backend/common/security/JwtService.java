package com.example.project_management_backend.common.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Signs and checks access tokens. A token only says who the user is; role and permissions are read from the
 * database on every request so that changes apply immediately.
 */
@Service
public class JwtService {

    private static final String ISSUER = "project-management";

    private final SecretKey key;
    private final Duration accessTokenLifetime;

    /** Startup fails when the secret is missing or shorter than 32 characters. */
    public JwtService(@Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-lifetime}") Duration accessTokenLifetime) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenLifetime = accessTokenLifetime;
    }

    public String createAccessToken(Long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenLifetime)))
                .signWith(key)
                .compact();
    }

    public long accessTokenSeconds() {
        return accessTokenLifetime.toSeconds();
    }

    /** Empty when the token is expired, altered, malformed or signed by someone else. */
    public Optional<Long> readUserId(String token) {
        try {
            String subject = Jwts.parser().verifyWith(key).requireIssuer(ISSUER).build()
                    .parseSignedClaims(token).getPayload().getSubject();
            return Optional.of(Long.valueOf(subject));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
