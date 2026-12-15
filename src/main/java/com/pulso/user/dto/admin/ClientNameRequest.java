package com.pulso.user.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClientNameRequest(
        @NotBlank(message = "Indica el nombre del socio")
        @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
        String name) {
}
