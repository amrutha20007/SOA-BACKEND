package com.bibliotech.auth.util;

import com.bibliotech.auth.entity.Role;
import com.bibliotech.auth.entity.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtUtilsTest {

    private static final String SECRET = "test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234";
    private final JwtUtils jwtUtils = new JwtUtils(SECRET, 60_000);
    private final User user = new User("asha", "x", "Asha", "asha@example.com", "S1", Role.LIBRARIAN);

    @Test
    void generatedTokenCarriesUsernameAndRole() {
        String token = jwtUtils.generateToken(user);

        assertThat(jwtUtils.validateToken(token)).isTrue();
        assertThat(jwtUtils.getUsernameFromToken(token)).isEqualTo("asha");
        assertThat(jwtUtils.getRoleFromToken(token)).isEqualTo("LIBRARIAN");
    }

    @Test
    void expiredTokenIsRejected() {
        String token = new JwtUtils(SECRET, -1_000).generateToken(user);

        assertThat(jwtUtils.validateToken(token)).isFalse();
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtUtils.generateToken(user);
        int middle = token.lastIndexOf('.') + 5;
        char other = token.charAt(middle) == 'A' ? 'B' : 'A';

        assertThat(jwtUtils.validateToken(token.substring(0, middle) + other + token.substring(middle + 1))).isFalse();
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = new JwtUtils(SECRET.toUpperCase(), 60_000).generateToken(user);

        assertThat(jwtUtils.validateToken(token)).isFalse();
    }
}
