package com.bibliotech.rental;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Signs JWTs for tests with a test-only secret. */
public final class TestTokens {

    public static final String SECRET = "test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234";

    private TestTokens() {}

    public static String bearer(String username, String role) {
        return build(username, role, 60_000);
    }

    public static String expired(String username, String role) {
        return build(username, role, -60_000);
    }

    private static String build(String username, String role, long lifetimeMs) {
        return "Bearer " + Jwts.builder()
                .subject(username)
                .claim("role", role)
                .claim("studentId", "ID-" + username)
                .expiration(new Date(System.currentTimeMillis() + lifetimeMs))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
