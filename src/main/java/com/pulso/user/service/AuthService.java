package com.pulso.user.service;

import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.pulso.membership.MembershipPlan;
import com.pulso.security.JwtService;
import com.pulso.user.dto.ActivateAccountRequest;
import com.pulso.user.dto.AuthResponse;
import com.pulso.user.dto.ChangePasswordRequest;
import com.pulso.user.dto.LoginRequest;
import com.pulso.user.dto.RegisterRequest;
import com.pulso.user.dto.UpdateProfileRequest;
import com.pulso.user.entity.RegistrationSource;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;
import com.pulso.user.verification.EmailVerificationService;

/**
 * Cuentas de los socios. Se entra con el correo y la contraseña; el teléfono es solo un
 * dato de contacto opcional.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailVerificationService emailVerificationService;
    private final String dummyPasswordHash;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EmailVerificationService emailVerificationService) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailVerificationService = emailVerificationService;
        this.dummyPasswordHash = passwordEncoder.encode("pulso-dummy-password");
    }

    /** Alta desde la web: la cuenta queda activa y el socio entra directamente (plan de prueba). */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya hay una cuenta con este correo. Inicia sesión o recupera la contraseña.");
        }

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPhone(normalizePhone(request.phone()));
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(Role.CLIENT);
        user.setRegistrationSource(RegistrationSource.WEB);
        user.setPlan(MembershipPlan.PRUEBA);
        user.setEmailVerified(false);
        user.setActive(true);

        return createResponse(userRepository.save(user));
    }

    /**
     * Alta de un socio hecha por el administrador en recepción (nombre y correo). La cuenta
     * queda pendiente de activar: el socio pide un código en /activar-cuenta y crea ahí su
     * contraseña. Mientras tanto ya se le pueden hacer reservas desde el panel.
     */
    @Transactional
    public User registerInPerson(String name, String rawEmail, String rawPhone) {
        String email = normalizeEmail(rawEmail);

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe un socio con este correo");
        }

        User user = new User();
        user.setName(name.trim());
        user.setEmail(email);
        user.setPhone(normalizePhone(rawPhone));
        user.setPassword(null);
        user.setRole(Role.CLIENT);
        user.setRegistrationSource(RegistrationSource.IN_PERSON);
        user.setPlan(MembershipPlan.PRUEBA);
        user.setEmailVerified(false);
        user.setActive(false);

        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        User user = userRepository.findByEmail(email).orElse(null);

        // Se comprueba siempre una contraseña (la real o una ficticia) para que la
        // respuesta tarde lo mismo exista o no el correo.
        boolean hasPassword = user != null && user.getPassword() != null;

        boolean passwordMatches = passwordEncoder.matches(
                request.password(),
                hasPassword ? user.getPassword() : dummyPasswordHash);

        if (user == null || !hasPassword || !user.isActive() || !passwordMatches) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Correo o contraseña incorrectos");
        }

        // Solo se avisa del bloqueo a quien conoce la contraseña.
        if (user.isBlocked()) {
            throw blockedAccount();
        }

        return createResponse(user);
    }

    /**
     * Renueva la sesión: la web lo llama al abrirse, así la sesión no caduca mientras
     * el socio siga usando la app. También devuelve sus datos actualizados.
     */
    @Transactional(readOnly = true)
    public AuthResponse refresh(String authenticatedEmail) {
        User user = userRepository.findByEmail(authenticatedEmail)
                .filter(User::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "La sesión ha caducado"));

        if (user.isBlocked()) {
            throw blockedAccount();
        }

        return createResponse(user);
    }

    private static ResponseStatusException blockedAccount() {
        return new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Tu cuenta está bloqueada. Si crees que es un error, habla con recepción.");
    }

    /**
     * Crea la contraseña con el código del correo. Sirve para activar una cuenta dada de
     * alta en recepción y para recuperar el acceso si se ha olvidado la contraseña.
     */
    @Transactional
    public AuthResponse activateAccount(ActivateAccountRequest request) {
        String email = normalizeEmail(request.email());

        User user = userRepository.findByEmail(email)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No hay ninguna cuenta con este correo"));

        if (user.isBlocked()) {
            throw blockedAccount();
        }

        emailVerificationService.verifyCode(email, request.code());

        user.setEmailVerified(true);
        user.setActive(true);
        user.setPassword(passwordEncoder.encode(request.password()));

        return createResponse(userRepository.save(user));
    }

    @Transactional
    public void changePassword(String authenticatedEmail, ChangePasswordRequest request) {
        User user = currentUser(authenticatedEmail);

        if (user.getPassword() == null
                || !passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La contraseña actual es incorrecta");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La nueva contraseña debe ser diferente de la actual");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
    }

    /** Cambia nombre, correo y teléfono. Si cambia el correo, la respuesta trae un token nuevo. */
    @Transactional
    public AuthResponse updateProfile(String authenticatedEmail, UpdateProfileRequest request) {
        User user = currentUser(authenticatedEmail);

        String name = request.name().trim();
        String email = normalizeEmail(request.email());

        if (user.isNameLocked() && !name.equals(user.getName())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "El gimnasio ha fijado tu nombre y no se puede cambiar. Contacta con ellos si hay un error.");
        }

        if (!email.equals(user.getEmail())) {
            if (userRepository.existsByEmail(email)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Este correo ya está asociado a otra cuenta");
            }
            user.setEmail(email);
            user.setEmailVerified(false);
        }

        user.setName(name);
        user.setPhone(normalizePhone(request.phone()));

        return createResponse(userRepository.save(user));
    }

    private User currentUser(String authenticatedEmail) {
        return userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "No se ha encontrado la cuenta"));
    }

    private AuthResponse createResponse(User user) {
        return new AuthResponse(
                jwtService.generateToken(user),
                user.getId(),
                user.getName(),
                user.getPhone(),
                user.getEmail(),
                user.getRole().name(),
                user.isNameLocked());
    }

    /** Correo en minúsculas y sin espacios: así «Ana@Mail.com» y «ana@mail.com» son la misma cuenta. */
    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El correo es obligatorio");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El correo electrónico no es válido");
        }
        return normalized;
    }

    /**
     * Teléfono opcional: vacío se guarda como nulo; si hay, se deja en formato internacional
     * («600 11 22 33» pasa a «+34600112233»).
     */
    public static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String normalized = phone.trim().replaceAll("[\\s().-]", "");
        if (normalized.startsWith("00")) {
            normalized = "+" + normalized.substring(2);
        } else if (normalized.matches("^[6-9]\\d{8}$")) {
            normalized = "+34" + normalized;
        }
        if (!normalized.matches("^\\+[1-9]\\d{7,14}$")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El teléfono no es válido. Ejemplo: 600 111 222");
        }
        return normalized;
    }
}
