package com.pulso.user.dto;

import com.pulso.user.verification.VerificationDelivery;

/**
 * @param demoCode código de verificación que la web enseña (en el proyecto no se envían correos)
 */
public record VerificationResponse(String message, String demoCode) {

    public VerificationResponse(String message) {
        this(message, null);
    }

    public static VerificationResponse from(VerificationDelivery delivery) {
        return new VerificationResponse(
                "Te hemos enviado un código al correo. En esta demo se muestra en pantalla.",
                delivery.demoCode());
    }
}
