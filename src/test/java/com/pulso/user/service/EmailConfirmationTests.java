package com.pulso.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulso.security.JwtService;
import com.pulso.user.dto.ConfirmEmailRequest;
import com.pulso.user.dto.LoginRequest;
import com.pulso.user.dto.RegisterRequest;
import com.pulso.user.entity.RegistrationSource;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;
import com.pulso.user.verification.EmailVerificationService;
import com.pulso.user.verification.VerificationDelivery;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

/** Quien se registra en la web no entra hasta confirmar su correo con el código. */
class EmailConfirmationTests {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserRepository repository = mock(UserRepository.class);
    private final EmailVerificationService verification = mock(EmailVerificationService.class);
    private AuthService service;

    @BeforeEach
    void setUp() {
        JwtService jwt = mock(JwtService.class);
        when(jwt.generateToken(any())).thenReturn("token");
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(verification.createVerification("ana@pulso.test")).thenReturn(new VerificationDelivery(null));
        service = new AuthService(repository, encoder, jwt, verification);
    }

    private User webUser(boolean verified) {
        User u = new User();
        u.setName("Ana");
        u.setEmail("ana@pulso.test");
        u.setPassword(encoder.encode("clave1234"));
        u.setRole(Role.CLIENT);
        u.setRegistrationSource(RegistrationSource.WEB);
        u.setActive(true);
        u.setEmailVerified(verified);
        return u;
    }

    private static HttpStatus status(Throwable e) {
        return HttpStatus.valueOf(((ResponseStatusException) e).getStatusCode().value());
    }

    @Test
    void elAltaEnviaElCodigoYNoAbreSesion() {
        when(repository.findByEmail("ana@pulso.test")).thenReturn(Optional.empty());

        var response = service.register(new RegisterRequest("Ana", "Ana@Pulso.test", "clave1234", null));

        assertThat(response.email()).isEqualTo("ana@pulso.test");
        assertThat(response.demoCode()).isNull();
        verify(verification).createVerification("ana@pulso.test");
    }

    @Test
    void sinConfirmarElCorreoNoSeEntra() {
        when(repository.findByEmail("ana@pulso.test")).thenReturn(Optional.of(webUser(false)));

        assertThatThrownBy(() -> service.login(new LoginRequest("ana@pulso.test", "clave1234")))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.PRECONDITION_REQUIRED));
    }

    @Test
    void conElCodigoCorrectoSeConfirmaYSeEntra() {
        User ana = webUser(false);
        when(repository.findByEmail("ana@pulso.test")).thenReturn(Optional.of(ana));

        var session = service.confirmEmail(new ConfirmEmailRequest("ana@pulso.test", "123456"));

        assertThat(session.token()).isEqualTo("token");
        assertThat(ana.isEmailVerified()).isTrue();
    }

    @Test
    void conUnCodigoMaloNoSeConfirma() {
        User ana = webUser(false);
        when(repository.findByEmail("ana@pulso.test")).thenReturn(Optional.of(ana));
        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "El código no es correcto"))
                .when(verification).verifyCode("ana@pulso.test", "000000");

        assertThatThrownBy(() -> service.confirmEmail(new ConfirmEmailRequest("ana@pulso.test", "000000")))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(ana.isEmailVerified()).isFalse();
    }

    @Test
    void unCorreoSinConfirmarSePuedeVolverARegistrar() {
        User squatter = webUser(false);
        when(repository.findByEmail("ana@pulso.test")).thenReturn(Optional.of(squatter));

        service.register(new RegisterRequest("Ana García", "ana@pulso.test", "otraClave99", null));

        assertThat(squatter.getName()).isEqualTo("Ana García");
        assertThat(encoder.matches("otraClave99", squatter.getPassword())).isTrue();
    }

    @Test
    void unCorreoYaConfirmadoNoSePuedeRegistrarOtraVez() {
        when(repository.findByEmail("ana@pulso.test")).thenReturn(Optional.of(webUser(true)));

        assertThatThrownBy(() -> service.register(new RegisterRequest("Otro", "ana@pulso.test", "clave1234", null)))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.CONFLICT));
        verify(verification, never()).createVerification(any());
    }
}
