package com.pulso.business;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

/**
 * Configuración del negocio: la lee cualquiera (la web se pinta con ella al arrancar).
 * No se puede cambiar desde la web: la marca, el color, los módulos y los términos los
 * configura quien mantiene la plataforma, directamente en la tabla business_settings.
 */
@RestController
public class BusinessController {

    public record BusinessDto(
            @NotBlank(message = "Pon el nombre del centro") @Size(max = 60) String name,
            @NotNull(message = "Elige el tipo de centro") BusinessType businessType,
            String businessTypeLabel,
            @NotBlank(message = "Escribe una frase para la portada") @Size(max = 160) String tagline,
            @NotNull @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "El color debe ser del tipo #ff5a36") String primaryColor,
            @Size(max = 500) @Pattern(regexp = "^(https?://.*)?$", message = "El logo debe ser una dirección http(s)") String logoUrl,
            @NotBlank @Size(max = 30) String classTerm,
            @NotBlank @Size(max = 30) String classTermPlural,
            @NotBlank @Size(max = 30) String memberTerm,
            @NotBlank @Size(max = 30) String memberTermPlural,
            @Size(max = 120) String street,
            @Size(max = 60) String city,
            @Size(max = 10) String postalCode,
            @Size(max = 30) String phone,
            @Email(message = "Correo no válido") @Size(max = 120) String email,
            @Size(max = 300) @Pattern(regexp = "^(https?://.*)?$", message = "Instagram debe ser una dirección http(s)") String instagramUrl,
            boolean moduleClasses,
            boolean moduleTraining,
            boolean moduleFees,
            LocalDateTime updatedAt) {

        static BusinessDto from(BusinessSettings b) {
            return new BusinessDto(b.getName(), b.getBusinessType(), b.getBusinessType().getLabel(), b.getTagline(),
                    b.getPrimaryColor(), b.getLogoUrl(), b.getClassTerm(), b.getClassTermPlural(), b.getMemberTerm(),
                    b.getMemberTermPlural(), b.getStreet(), b.getCity(), b.getPostalCode(), b.getPhone(), b.getEmail(),
                    b.getInstagramUrl(), b.isModuleClasses(), b.isModuleTraining(), b.isModuleFees(), b.getUpdatedAt());
        }
    }

    private final BusinessSettingsRepository repository;

    public BusinessController(BusinessSettingsRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/api/business")
    @Transactional(readOnly = true)
    public BusinessDto get() {
        return BusinessDto.from(load());
    }

    private BusinessSettings load() {
        return repository.findById(1)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Falta la configuración del negocio"));
    }

}
