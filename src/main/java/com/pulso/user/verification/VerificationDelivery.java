package com.pulso.user.verification;

/**
 * Resultado de pedir un código. Sin SMS ni bot, el código se devuelve para que la
 * web lo muestre (modo demo del proyecto).
 */
public record VerificationDelivery(String demoCode) {
}
