package com.pulso.user.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.pulso.user.dto.AuthResponse;
import com.pulso.user.dto.ChangePasswordRequest;
import com.pulso.user.dto.UpdateProfileRequest;
import com.pulso.user.service.AuthService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AuthService authService;

    public AccountController(AuthService authService) {
        this.authService = authService;
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication) {
        authService.changePassword(authentication.getName(), request);
    }

    /** Nombre, correo y teléfono. Si cambia el correo, devuelve un token nuevo. */
    @PatchMapping("/profile")
    public AuthResponse updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            Authentication authentication) {
        return authService.updateProfile(authentication.getName(), request);
    }
}
