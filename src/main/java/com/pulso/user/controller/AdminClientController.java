
package com.pulso.user.controller;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.dto.BookingResponse;
import com.pulso.user.dto.admin.InPersonClientRequest;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;
import com.pulso.user.service.AuthService;
import com.pulso.user.dto.admin.AdminClientResponse;
import com.pulso.user.service.AdminClientService;

import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

import com.pulso.user.dto.admin.ClientNameRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/clients")
@PreAuthorize("hasRole('ADMIN')")
public class AdminClientController {

    private final AdminClientService adminClientService;
    private final AuthService authService;
    private final ActivityEventService activityEventService;
    private final UserRepository userRepository;

    public AdminClientController(
            AdminClientService adminClientService,
            AuthService authService,
            ActivityEventService activityEventService,
            UserRepository userRepository) {
        this.adminClientService = adminClientService;
        this.authService = authService;
        this.activityEventService = activityEventService;
        this.userRepository = userRepository;
    }

    /**
     * Alta presencial: el socio da su nombre y correo en recepción y
     * activa la cuenta después en la web (pide ahí su código y crea la contraseña).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminClientResponse createInPersonClient(
            @Valid @RequestBody InPersonClientRequest request,
            Authentication authentication) {

        User client = authService.registerInPerson(request.name(), request.email(), request.phone());

        activityEventService.record(
                "CLIENT_CREATED_IN_PERSON",
                "Socio " + client.getName() + " dado de alta en recepción (pendiente de activar)",
                null,
                userRepository.findByEmail(authentication.getName()).orElse(null));

        return AdminClientResponse.fromEntity(client);
    }

    @GetMapping
    public List<AdminClientResponse> findClients(
            @RequestParam(required = false) String search) {
        return adminClientService.findClients(search);
    }

    @GetMapping("/{id}")
    public AdminClientResponse findClient(@PathVariable Long id) {
        return adminClientService.findClient(id);
    }

    @GetMapping("/{id}/bookings")
    public List<BookingResponse> findClientBookings(
            @PathVariable Long id) {
        return adminClientService.findClientBookings(id);
    }

    @GetMapping("/{id}/upcoming-bookings")
    public List<BookingResponse> findUpcomingBookings(
            @PathVariable Long id) {
        return adminClientService.findUpcomingBookings(id);
    }

    /** Corrige el nombre; el socio ya no podrá cambiarlo desde su cuenta. */
    @PatchMapping("/{id}/name")
    public AdminClientResponse rename(
            @PathVariable Long id,
            @Valid @RequestBody ClientNameRequest request,
            Authentication authentication) {

        AdminClientResponse client = adminClientService.rename(id, request.name());
        record(authentication, "CLIENT_RENAMED", "Nombre del socio #" + id + " cambiado a " + client.getName());
        return client;
    }

    @PatchMapping("/{id}/block")
    public AdminClientResponse block(@PathVariable Long id, Authentication authentication) {
        AdminClientResponse client = adminClientService.setBlocked(id, true);
        record(authentication, "CLIENT_BLOCKED", "Socio " + client.getName() + " bloqueado");
        return client;
    }

    @PatchMapping("/{id}/unblock")
    public AdminClientResponse unblock(@PathVariable Long id, Authentication authentication) {
        AdminClientResponse client = adminClientService.setBlocked(id, false);
        record(authentication, "CLIENT_UNBLOCKED", "Socio " + client.getName() + " desbloqueado");
        return client;
    }

    /** Borra los datos personales del socio y cancela sus reservas futuras. */
    @DeleteMapping("/{id}")
    public Map<String, Integer> delete(@PathVariable Long id, Authentication authentication) {
        String name = adminClientService.findClient(id).getName();
        int cancelled = adminClientService.delete(id);
        record(authentication, "CLIENT_DELETED",
                "Socio " + name + " eliminado" + (cancelled > 0 ? " (" + cancelled + " reservas futuras canceladas)" : ""));
        return Map.of("cancelledBookings", cancelled);
    }

    private void record(Authentication authentication, String type, String description) {
        activityEventService.record(
                type,
                description,
                null,
                userRepository.findByEmail(authentication.getName()).orElse(null));
    }
}
