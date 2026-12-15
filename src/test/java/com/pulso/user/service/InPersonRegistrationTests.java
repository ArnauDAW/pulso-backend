package com.pulso.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pulso.security.JwtService;
import com.pulso.user.entity.RegistrationSource;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;
import com.pulso.user.verification.EmailVerificationService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class InPersonRegistrationTests {

    private UserRepository repository;
    private EmailVerificationService verification;
    private AuthService service;

    @BeforeEach
    void setUp() {
        repository = mock(UserRepository.class);
        verification = mock(EmailVerificationService.class);
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new AuthService(repository, new BCryptPasswordEncoder(4), mock(JwtService.class), verification);
    }

    @Test
    void createsAPendingClientWithoutSendingACode() {
        User client = service.registerInPerson("  Ana García ", " Ana@Correo.com ", "600 111 999");

        assertThat(client.getName()).isEqualTo("Ana García");
        assertThat(client.getEmail()).isEqualTo("ana@correo.com");
        assertThat(client.getPhone()).isEqualTo("+34600111999");
        assertThat(client.getRole()).isEqualTo(Role.CLIENT);
        assertThat(client.getRegistrationSource()).isEqualTo(RegistrationSource.IN_PERSON);
        assertThat(client.isActive()).isFalse();
        assertThat(client.isEmailVerified()).isFalse();
        assertThat(client.getPassword()).isNull();
        // El código se pide al activar la cuenta, no en el alta.
        verifyNoInteractions(verification);
    }

    @Test
    void rejectsAnEmailThatAlreadyHasAnAccount() {
        when(repository.existsByEmail("ana@correo.com")).thenReturn(true);

        assertThatThrownBy(() -> service.registerInPerson("Ana", "ana@correo.com", null))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void rejectsAnInvalidEmailOrPhone() {
        assertThatThrownBy(() -> service.registerInPerson("Ana", "ana-sin-arroba", null))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.registerInPerson("Ana", "ana@correo.com", "12"))
                .isInstanceOf(ResponseStatusException.class);
    }
}
