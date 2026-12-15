package com.pulso.user.verification;

/**
 * Resultado de pedir un código. Con servidor de correo {@code demoCode} es nulo: el código
 * solo llega por correo. Sin él (demo local) se devuelve para que la web lo muestre.
 */
public record VerificationDelivery(String demoCode) {
}
