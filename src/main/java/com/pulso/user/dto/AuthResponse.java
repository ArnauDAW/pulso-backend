package com.pulso.user.dto;

/**
 * @param nameLocked el administrador ha fijado el nombre y el socio ya no puede cambiarlo
 */
public record AuthResponse(
        String token,
        Long id,
        String name,
        String phone,
        String email,
        String role,
        boolean nameLocked) {
}
