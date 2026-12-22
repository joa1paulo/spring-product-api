package com.joao1paulo.springproductapi.service;

import com.joao1paulo.springproductapi.dto.auth.AuthResponse;
import com.joao1paulo.springproductapi.dto.auth.LoginRequest;
import com.joao1paulo.springproductapi.dto.auth.RegisterRequest;
import com.joao1paulo.springproductapi.dto.auth.UserResponse;
import com.joao1paulo.springproductapi.exception.EmailAlreadyRegisteredException;
import com.joao1paulo.springproductapi.exception.InvalidCredentialsException;
import com.joao1paulo.springproductapi.model.Role;
import com.joao1paulo.springproductapi.model.User;
import com.joao1paulo.springproductapi.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TokenService tokenService;

    @InjectMocks
    private AuthService authService;

    @Test
    void shouldRegisterUserWithNormalizedEmailEncodedPasswordAndUserRole() {
        RegisterRequest request = new RegisterRequest("  Alice  ", "  ALICE@Example.com ", "secret123");
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$10$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(1L);
            return u;
        });

        UserResponse response = authService.register(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("alice@example.com");
        assertThat(captor.getValue().getPassword()).isEqualTo("$2a$10$encoded");
        assertThat(captor.getValue().getRole()).isEqualTo(Role.USER);
        assertThat(response.role()).isEqualTo(Role.USER);
    }

    @Test
    void shouldThrowConflictWhenEmailAlreadyExists() {
        RegisterRequest request = new RegisterRequest("Alice", "alice@example.com", "secret123");
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void shouldLoginSuccessfullyAndReturnJwt() {
        User user = new User("Alice", "alice@example.com", "$2a$10$encoded", Role.USER);
        user.setId(1L);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret123", "$2a$10$encoded")).thenReturn(true);
        when(tokenService.generateToken(user)).thenReturn("jwt-token");
        when(tokenService.getExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new LoginRequest("ALICE@example.com", "secret123"));

        assertThat(response.token()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(3600L);
        assertThat(response.user().email()).isEqualTo("alice@example.com");
    }

    @Test
    void shouldThrowSameInvalidCredentialsForUnknownEmailOrWrongPassword() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@example.com", "secret123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");

        User user = new User("Alice", "alice@example.com", "$2a$10$encoded", Role.USER);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongpass", "$2a$10$encoded")).thenReturn(false);
        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "wrongpass")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
    }
}