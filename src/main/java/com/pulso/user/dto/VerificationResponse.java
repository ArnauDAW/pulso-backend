package com.pulso.user.dto;

import com.pulso.user.verification.VerificationDelivery;

/**
 * @param demoCode código que la web enseña en pantalla; nulo cuando el código se ha enviado por correo
 */
public record VerificationResponse(String message, String demoCode) {

    public VerificationResponse(String message) {
        this(message, null);
    }

    public static VerificationResponse from(VerificationDelivery delivery) {
        return new VerificationResponse(
                delivery.demoCode() == null
                        ? "Te hemos enviado un código de seis cifras al correo. Caduca en 10 minutos."
                        : "Código generado. En esta demo sin servidor de correo se muestra en pantalla.",
                delivery.demoCode());
    }
}
