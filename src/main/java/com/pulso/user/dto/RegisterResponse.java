package com.pulso.user.dto;

/**
 * Alta hecha: falta confirmar el correo. La sesión no se abre hasta que el socio introduce
 * el código que le ha llegado.
 *
 * @param demoCode código para enseñar en pantalla; nulo cuando se ha enviado por correo
 */
public record RegisterResponse(String email, String message, String demoCode) {
}
