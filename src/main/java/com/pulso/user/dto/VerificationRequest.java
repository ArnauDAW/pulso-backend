package com.pulso.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerificationRequest(
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo electrónico no es válido")
        @Size(max = 150)
        String email) {
}
