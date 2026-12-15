package com.pulso.booking.entity;

/**
 * Ciclo de vida de una reserva:
 * CONFIRMED  al reservar (web o presencial).
 * COMPLETED  cuando el admin la marca o, si no, a las 00:00 del día siguiente.
 * NO_SHOW    si el admin indica que el socio no se presentó.
 * CANCELLED  si se cancela antes de que empiece la clase. Si el socio la cancela
 *            con menos de {@code BookingManager.LATE_CANCEL_HOURS} horas de
 *            antelación queda marcada como cancelación tardía y gasta la clase del plan.
 */
public enum BookingStatus {
    CONFIRMED,
    CANCELLED,
    COMPLETED,
    NO_SHOW
}
