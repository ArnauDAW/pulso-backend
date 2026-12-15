package com.pulso.user.controller;

import java.time.Duration;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.pulso.security.RateLimiter;
import com.pulso.user.dto.ActivateAccountRequest;
import com.pulso.user.dto.ConfirmEmailRequest;
import com.pulso.user.dto.RegisterResponse;
import com.pulso.user.dto.AuthResponse;
import com.pulso.user.dto.LoginRequest;
import com.pulso.user.dto.RegisterRequest;
import com.pulso.user.dto.VerificationRequest;
import com.pulso.user.dto.VerificationResponse;
import com.pulso.user.service.AuthService;
import com.pulso.user.verification.EmailVerificationService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Duration QUARTER_HOUR = Duration.ofMinutes(15);
    private static final Duration HOUR = Duration.ofHours(1);

    private final AuthService authService;
    private final EmailVerificationService emailVerificationService;
    private final RateLimiter rateLimiter;

    public AuthController(
            AuthService authService,
            EmailVerificationService emailVerificationService,
            RateLimiter rateLimiter) {
        this.authService = authService;
        this.emailVerificationService = emailVerificationService;
        this.rateLimiter = rateLimiter;
    }

    /** Alta desde la web: crea la cuenta y envía el código para confirmar el correo. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest http) {
        rateLimiter.check("register:" + RateLimiter.clientIp(http), 5, HOUR);
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest http) {
        // Por IP (muchas cuentas desde el mismo sitio) y por correo (una cuenta desde muchos sitios)
        rateLimiter.check("login-ip:" + RateLimiter.clientIp(http), 20, QUARTER_HOUR);
        rateLimiter.check("login-email:" + emailKey(request.email()), 8, QUARTER_HOUR);
        return authService.login(request);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(Authentication authentication) {
        if (authentication == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión ha caducado");
        }
        return authService.refresh(authentication.getName());
    }

    /** Confirma el correo de un alta de la web con el código y abre la sesión. */
    @PostMapping("/confirm-email")
    public AuthResponse confirmEmail(
            @Valid @RequestBody ConfirmEmailRequest request,
            HttpServletRequest http) {
        rateLimiter.check("activate-ip:" + RateLimiter.clientIp(http), 20, QUARTER_HOUR);
        rateLimiter.check("activate-email:" + emailKey(request.email()), 10, QUARTER_HOUR);
        return authService.confirmEmail(request);
    }

    /** Crea la contraseña con el código: activa una cuenta de recepción o recupera el acceso. */
    @PostMapping("/activate")
    public AuthResponse activateAccount(
            @Valid @RequestBody ActivateAccountRequest request,
            HttpServletRequest http) {
        rateLimiter.check("activate-ip:" + RateLimiter.clientIp(http), 20, QUARTER_HOUR);
        rateLimiter.check("activate-email:" + emailKey(request.email()), 10, QUARTER_HOUR);
        return authService.activateAccount(request);
    }

    /** Pide un código al correo (en la demo se devuelve para enseñarlo en pantalla). */
    @PostMapping("/verification/request")
    public VerificationResponse requestVerification(
            @Valid @RequestBody VerificationRequest request,
            HttpServletRequest http) {
        rateLimiter.check("code-ip:" + RateLimiter.clientIp(http), 15, HOUR);
        rateLimiter.check("code-email:" + emailKey(request.email()), 5, HOUR);
        return VerificationResponse.from(
                emailVerificationService.createVerification(AuthService.normalizeEmail(request.email())));
    }

    private static String emailKey(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
