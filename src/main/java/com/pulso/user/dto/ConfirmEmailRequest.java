package com.pulso.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Confirma el correo de una cuenta creada en la web con el código que le ha llegado. */
public record ConfirmEmailRequest(
        @NotBlank(message = "El correo es obligatorio")
        @Size(max = 150)
        String email,
        @NotBlank(message = "El código es obligatorio")
        @Pattern(regexp = "\\d{6}", message = "El código debe tener 6 cifras")
        String code) {
}
