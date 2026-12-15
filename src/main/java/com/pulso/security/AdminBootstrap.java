package com.pulso.security;

import com.pulso.user.entity.RegistrationSource;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "PULSO_ADMIN_BOOTSTRAP_ENABLED", havingValue = "true")
public class AdminBootstrap implements CommandLineRunner {

        private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

        private final UserRepository userRepository;
        private final PasswordEncoder passwordEncoder;

        @Value("${PULSO_ADMIN_NAME:}")
        private String adminName;

        @Value("${PULSO_ADMIN_EMAIL:}")
        private String adminEmail;

        @Value("${PULSO_ADMIN_PASSWORD:}")
        private String adminPassword;

        public AdminBootstrap(
                        UserRepository userRepository,
                        PasswordEncoder passwordEncoder) {
                this.userRepository = userRepository;
                this.passwordEncoder = passwordEncoder;
        }

        @Override
        public void run(String... args) {
                if (adminName.isBlank()
                                || adminEmail.isBlank()
                                || adminPassword.isBlank()) {
                        throw new IllegalStateException(
                                        "Faltan PULSO_ADMIN_NAME, "
                                                        + "PULSO_ADMIN_EMAIL o PULSO_ADMIN_PASSWORD.");
                }

                if (adminPassword.length() < 12) {
                        throw new IllegalStateException(
                                        "La contraseña inicial debe tener "
                                                        + "al menos 12 caracteres.");
                }

                String email = adminEmail.trim().toLowerCase(java.util.Locale.ROOT);

                if (userRepository.existsByEmail(email)) {
                        log.warn(
                                        "Ya existe una cuenta con ese correo. "
                                                        + "No se ha modificado ninguna cuenta.");
                        return;
                }

                User admin = new User();
                admin.setName(adminName.trim());
                admin.setEmail(email);
                admin.setPassword(passwordEncoder.encode(adminPassword));
                admin.setRole(Role.ADMIN);
                admin.setRegistrationSource(RegistrationSource.WEB);
                admin.setActive(true);
                admin.setEmailVerified(true);

                userRepository.save(admin);

                log.info(
                                "Cuenta ADMIN creada correctamente. "
                                                + "No se ha registrado la contraseña.");
        }
}
