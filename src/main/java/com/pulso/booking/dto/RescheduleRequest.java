package com.pulso.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/** Nueva fecha y hora de inicio de una reserva. */
public record RescheduleRequest(
        @NotNull(message = "Indica la nueva fecha y hora")
        LocalDateTime startTime) {
}
