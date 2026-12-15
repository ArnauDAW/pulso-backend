package com.pulso.user.verification;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

/**
 * Códigos de un solo uso enviados al correo: sirven para activar una cuenta dada de alta
 * en recepción y para recuperar la contraseña. PULSO no tiene servidor de correo: el
 * código se devuelve a la web, que lo muestra (modo demo del proyecto).
 */
@Service
public class EmailVerificationService {

    private static final int CODE_LENGTH = 6;
    private static final int EXPIRATION_MINUTES = 10;
    private static final int MAX_ATTEMPTS = 5;
    private static final Logger logger = LoggerFactory.getLogger(EmailVerificationService.class);

    private final boolean devMode;
    private final EmailVerificationRepository repository;
    private final UserRepository userRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public EmailVerificationService(
            EmailVerificationRepository repository,
            UserRepository userRepository,
            @Value("${app.verification.dev-mode:false}") boolean devMode) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.devMode = devMode;
    }

    /** Código para crear o cambiar la contraseña de una cuenta que existe y no está bloqueada ni eliminada. */
    @Transactional
    public VerificationDelivery createVerification(String email) {
        User user = userRepository.findByEmail(email)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "No hay ninguna cuenta con este correo"));

        if (user.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Tu cuenta está bloqueada. Habla con recepción.");
        }

        repository.invalidatePendingByEmail(email);

        String code = generateCode();
        EmailVerification verification = new EmailVerification();
        verification.setEmail(email);
        verification.setPurpose(user.getPassword() == null ? "ACTIVATION" : "PASSWORD_RESET");
        verification.setUsed(false);
        verification.setCodeHash(hashCode(code));
        verification.setExpiresAt(LocalDateTime.now().plusMinutes(EXPIRATION_MINUTES));
        verification.setAttempts(0);
        repository.save(verification);

        if (devMode) {
            logger.info("Código de verificación generado para {}", email);
        }

        return new VerificationDelivery(code);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = ResponseStatusException.class)
    public void verifyCode(String email, String code) {
        EmailVerification verification = repository
                .findTopByEmailAndUsedFalseOrderByCreatedAtDesc(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Primero pide un código"));

        if (!verification.getExpiresAt().isAfter(LocalDateTime.now())) {
            verification.setUsed(true);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El código ha caducado. Pide otro.");
        }

        if (verification.getAttempts() >= MAX_ATTEMPTS) {
            verification.setUsed(true);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Se ha superado el número de intentos");
        }

        verification.setAttempts(verification.getAttempts() + 1);

        if (code == null
                || !code.matches("\\d{" + CODE_LENGTH + "}")
                || !verification.getCodeHash().equals(hashCode(code))) {
            boolean exhausted = verification.getAttempts() >= MAX_ATTEMPTS;
            if (exhausted) {
                verification.setUsed(true);
            }
            throw new ResponseStatusException(
                    exhausted ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.BAD_REQUEST,
                    exhausted ? "Se ha superado el número de intentos" : "El código no es correcto");
        }

        verification.setUsed(true);
    }

    private String generateCode() {
        int number = secureRandom.nextInt((int) Math.pow(10, CODE_LENGTH));
        return String.format("%0" + CODE_LENGTH + "d", number);
    }

    private String hashCode(String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(code.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception exception) {
            throw new IllegalStateException("No se pudo procesar el código de verificación", exception);
        }
    }
}
