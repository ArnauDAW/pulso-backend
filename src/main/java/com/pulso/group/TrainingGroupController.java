package com.pulso.group;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Grupos de entreno fijos (solo administradores; la ruta /api/admin/** ya lo exige). */
@RestController
@RequestMapping("/api/admin/groups")
public class TrainingGroupController {

    /** Fechas de la actividad como se leen en España: 31/12/2026. */
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record CreateGroupRequest(
            @NotNull @Size(max = 80) String name,
            @NotNull List<Long> slotIds,
            @NotNull List<Long> memberIds,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate) {
    }

    public record ExtendRequest(@NotNull LocalDate endDate) {
    }

    public record MemberRequest(@NotNull Long userId) {
    }

    public record GuestRequest(@NotNull Long userId, @NotNull java.time.LocalDateTime startTime) {
    }

    private final TrainingGroupService service;
    private final ActivityEventService activity;
    private final UserRepository users;

    public TrainingGroupController(TrainingGroupService service, ActivityEventService activity, UserRepository users) {
        this.service = service;
        this.activity = activity;
        this.users = users;
    }

    @GetMapping
    public List<TrainingGroupService.GroupInfo> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TrainingGroupService.ScheduleResult create(@Valid @RequestBody CreateGroupRequest request, Authentication auth) {
        var result = service.create(request.name(), request.slotIds(), request.memberIds(), request.startDate(), request.endDate());
        activity.record("GROUP_CREATED", "Grupo «" + result.group().name() + "» creado: " + result.group().members().size()
                + " socios, " + result.created() + " plazas reservadas hasta el " + DAY.format(result.group().endDate()), null, admin(auth));
        return result;
    }

    @PostMapping("/{id}/extend")
    public TrainingGroupService.ScheduleResult extend(@PathVariable Long id, @Valid @RequestBody ExtendRequest request,
                                                      Authentication auth) {
        var result = service.extend(id, request.endDate());
        activity.record("GROUP_EXTENDED", "Grupo «" + result.group().name() + "» ampliado hasta el "
                + DAY.format(result.group().endDate()) + " (" + result.created() + " plazas nuevas)", null, admin(auth));
        return result;
    }

    @PostMapping("/{id}/members")
    public TrainingGroupService.ScheduleResult addMember(@PathVariable Long id, @Valid @RequestBody MemberRequest request,
                                                         Authentication auth) {
        var result = service.addMember(id, request.userId());
        String name = result.group().members().stream().filter(m -> m.id().equals(request.userId()))
                .map(TrainingGroupService.MemberInfo::name).findFirst().orElse("Socio");
        activity.record("GROUP_MEMBER_ADDED", name + " entra en el grupo «" + result.group().name() + "»", null, admin(auth));
        return result;
    }

    @PostMapping("/{id}/guests")
    public TrainingGroupService.ScheduleResult addGuest(@PathVariable Long id, @Valid @RequestBody GuestRequest request,
                                                        Authentication auth) {
        var result = service.addGuest(id, request.userId(), request.startTime());
        String name = users.findById(request.userId()).map(User::getName).orElse("Socio");
        activity.record("GROUP_GUEST_ADDED", name + " viene a una sesión del grupo «" + result.group().name() + "» ("
                + request.startTime().toLocalDate() + " " + request.startTime().toLocalTime() + ")", null, admin(auth));
        return result;
    }

    @DeleteMapping("/{id}/members/{userId}")
    public TrainingGroupService.GroupInfo removeMember(@PathVariable Long id, @PathVariable Long userId, Authentication auth) {
        var group = service.removeMember(id, userId);
        String name = users.findById(userId).map(User::getName).orElse("Socio");
        activity.record("GROUP_MEMBER_REMOVED", name + " sale del grupo «" + group.name() + "»", null, admin(auth));
        return group;
    }

    @PostMapping("/{id}/end")
    public TrainingGroupService.GroupInfo end(@PathVariable Long id, Authentication auth) {
        var group = service.end(id);
        activity.record("GROUP_ENDED", "Grupo «" + group.name() + "» terminado: sus plazas futuras quedan libres", null, admin(auth));
        return group;
    }

    private User admin(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesión no válida"));
    }
}
