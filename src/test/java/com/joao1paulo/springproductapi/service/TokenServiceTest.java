package com.joao1paulo.springproductapi.service;

import com.joao1paulo.springproductapi.model.Role;
import com.joao1paulo.springproductapi.model.User;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenServiceTest {

    private static final String VALID_SECRET = "test-secret-key-with-more-than-32-characters-12345";

    @Test
    void shouldGenerateAndParseValidToken() {
        TokenService tokenService = new TokenService(VALID_SECRET, 60);
        User user = new User("Alice", "alice@example.com", "hashed", Role.ADMIN);

        String token = tokenService.generateToken(user);
        Optional<TokenService.TokenPayload> payload = tokenService.parseToken(token);

        assertThat(payload).isPresent();
        assertThat(payload.get().email()).isEqualTo("alice@example.com");
        assertThat(payload.get().role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void shouldRejectTamperedToken() {
        TokenService tokenService = new TokenService(VALID_SECRET, 60);
        User user = new User("Alice", "alice@example.com", "hashed", Role.USER);

        String token = tokenService.generateToken(user) + "tampered";

        assertThat(tokenService.parseToken(token)).isEmpty();
    }

    @Test
    void shouldRejectExpiredToken() {
        TokenService tokenService = new TokenService(VALID_SECRET, -1);
        User user = new User("Alice", "alice@example.com", "hashed", Role.USER);

        String expiredToken = tokenService.generateToken(user);

        assertThat(tokenService.parseToken(expiredToken)).isEmpty();
    }

    @Test
    void shouldFailFastWhenSecretIsTooShort() {
        assertThatThrownBy(() -> new TokenService("short-secret", 60))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32 bytes");
    }
}