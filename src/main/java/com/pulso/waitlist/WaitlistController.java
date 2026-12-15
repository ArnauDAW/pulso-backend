package com.pulso.waitlist;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Lista de espera: el socio se apunta y sale; el administrador ve todas las colas. */
@RestController
public class WaitlistController {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm");

    public record JoinRequest(@NotNull Long classId, @NotNull LocalDateTime startTime) {
    }

    private final WaitlistService service;
    private final UserRepository users;
    private final ActivityEventService activity;

    public WaitlistController(WaitlistService service, UserRepository users, ActivityEventService activity) {
        this.service = service;
        this.users = users;
        this.activity = activity;
    }

    @PostMapping("/api/waitlist")
    @ResponseStatus(HttpStatus.CREATED)
    public WaitlistService.WaitlistEntryResponse join(@Valid @RequestBody JoinRequest request, Authentication authentication) {
        User user = currentUser(authentication);
        if (user.getRole() != Role.CLIENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los socios se apuntan a la lista de espera");
        }
        WaitlistService.WaitlistEntryResponse entry = service.join(user, request.classId(), request.startTime());
        activity.record("WAITLIST_JOINED", user.getName() + " se apunta a la lista de espera de " + entry.className()
                + " del " + entry.startTime().format(WHEN) + " (puesto " + entry.position() + ")", null, user);
        return entry;
    }

    @GetMapping("/api/waitlist/my")
    public List<WaitlistService.WaitlistEntryResponse> mine(Authentication authentication) {
        return service.forClient(currentUser(authentication).getId());
    }

    @DeleteMapping("/api/waitlist/{id}")
    public WaitlistService.WaitlistEntryResponse leave(@PathVariable Long id, Authentication authentication) {
        User user = currentUser(authentication);
        return service.leave(id, user, user.getRole() == Role.ADMIN);
    }

    /** Todas las colas de sesiones futuras (la ruta /api/admin/** ya exige ser administrador). */
    @GetMapping("/api/admin/waitlist")
    public List<WaitlistService.WaitlistEntryResponse> all() {
        return service.upcoming();
    }

    private User currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Debes iniciar sesión");
        }
        return users.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No se ha encontrado el usuario"));
    }
}
