package com.pulso.user.dto.admin;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Datos mínimos para dar de alta a un socio en recepción. */
public record InPersonClientRequest(
        @NotBlank(message = "Indica el nombre completo del socio")
        @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
        String name,

        @NotBlank(message = "Indica el correo del socio")
        @Email(message = "El correo electrónico no es válido")
        @Size(max = 150)
        String email,

        @Size(max = 20, message = "El teléfono no es válido")
        String phone) {
}
