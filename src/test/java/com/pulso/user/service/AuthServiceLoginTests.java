package com.pulso.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulso.security.JwtService;
import com.pulso.user.dto.LoginRequest;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;
import com.pulso.user.verification.EmailVerificationService;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AuthServiceLoginTests {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UserRepository repository;
    private AuthService service;

    @BeforeEach
    void setUp() {
        repository = mock(UserRepository.class);
        JwtService jwt = mock(JwtService.class);
        when(jwt.generateToken(org.mockito.ArgumentMatchers.any())).thenReturn("token");
        service = new AuthService(repository, encoder, jwt, mock(EmailVerificationService.class));
    }

    private static LoginRequest request(String email, String password) {
        return new LoginRequest(email, password);
    }

    private User activeUser(String password) {
        User user = new User();
        user.setName("Socio");
        user.setEmail("socio@pulso.test");
        user.setPassword(encoder.encode(password));
        user.setActive(true);
        user.setEmailVerified(true);
        user.setRole(com.pulso.user.entity.Role.CLIENT);
        return user;
    }

    @Test
    void unknownEmailIsRejectedWithTheSameErrorAsAWrongPassword() {
        when(repository.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(request("nadie@pulso.test", "loquesea123")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                        .isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void wrongPasswordIsRejected() {
        when(repository.findByEmail("socio@pulso.test")).thenReturn(Optional.of(activeUser("correcta123")));

        assertThatThrownBy(() -> service.login(request("Socio@Pulso.test ", "incorrecta123")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                        .isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void accountWithoutPasswordIsRejected() {
        User partial = activeUser("x");
        partial.setPassword(null);
        when(repository.findByEmail("socio@pulso.test")).thenReturn(Optional.of(partial));

        assertThatThrownBy(() -> service.login(request("Socio@Pulso.test ", "x")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void correctCredentialsLogIn() {
        when(repository.findByEmail("socio@pulso.test")).thenReturn(Optional.of(activeUser("correcta123")));

        assertThat(service.login(request("Socio@Pulso.test ", "correcta123")).token()).isEqualTo("token");
    }
}
