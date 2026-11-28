package com.bibliotech.auth.service;

import com.bibliotech.auth.dto.LoginRequest;
import com.bibliotech.auth.dto.RegisterRequest;
import com.bibliotech.auth.entity.Role;
import com.bibliotech.auth.entity.User;
import com.bibliotech.auth.exception.ConflictException;
import com.bibliotech.auth.exception.InvalidCredentialsException;
import com.bibliotech.auth.repository.UserRepository;
import com.bibliotech.auth.util.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final AuthService service = new AuthService(users, encoder,
            new JwtUtils("test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234", 60_000));

    @Test
    void publicRegistrationAlwaysCreatesStudent() {
        when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        var response = service.register(new RegisterRequest("mal", "secret1", "Mal", "m@x.com", "S9", Role.ADMIN));

        assertThat(response.getRole()).isEqualTo(Role.STUDENT);
    }

    @Test
    void duplicateUsernameIsAConflict() {
        when(users.existsByUsername("mal")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("mal", "secret1", "Mal", "m@x.com", null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void correctPasswordReturnsToken() {
        when(users.findByUsername("asha")).thenReturn(Optional.of(
                new User("asha", encoder.encode("pw1234"), "Asha", "a@x.com", "S1", Role.STUDENT)));

        assertThat(service.login(new LoginRequest("asha", "pw1234")).getToken()).isNotBlank();
    }

    @Test
    void wrongPasswordIsRejected() {
        when(users.findByUsername("asha")).thenReturn(Optional.of(
                new User("asha", encoder.encode("pw1234"), "Asha", "a@x.com", "S1", Role.STUDENT)));

        assertThatThrownBy(() -> service.login(new LoginRequest("asha", "nope")))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
