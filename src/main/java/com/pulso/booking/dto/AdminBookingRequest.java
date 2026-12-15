package com.pulso.booking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Reserva hecha por el administrador en recepción para un socio. */
public record AdminBookingRequest(
        @NotNull(message = "Debes indicar el socio") @Positive Long clientId,
        @NotNull(message = "Debes seleccionar una clase") @Positive Long classId,
        @NotNull(message = "Debes seleccionar la sesión") LocalDateTime startTime,
        @Size(max = 500, message = "Las notas no pueden superar los 500 caracteres") String notes) {
}
