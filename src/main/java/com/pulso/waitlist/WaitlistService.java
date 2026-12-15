package com.pulso.waitlist;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.booking.service.BookingManager;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.gymclass.repository.GymClassRepository;
import com.pulso.membership.MembershipService;
import com.pulso.schedule.ClassSlot;
import com.pulso.schedule.ScheduleService;
import com.pulso.user.entity.User;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lista de espera de las sesiones completas.
 *
 * <p>Un socio se apunta cuando no quedan plazas. Si alguien libera la suya con más de
 * {@link BookingManager#LATE_CANCEL_HOURS} horas de margen, la plaza pasa al primero de la
 * lista que pueda reservarla (le quedan clases en el plan y no tiene otra clase a esa hora).
 * Con menos margen la plaza queda libre para quien la reserve antes: así nadie se encuentra
 * con una clase reservada sin tiempo de enterarse.
 */
@Service
public class WaitlistService {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm");

    /** Una espera con su puesto en la cola (1 = el siguiente en entrar). */
    public record WaitlistEntryResponse(Long id, Long classId, String className, LocalDateTime startTime,
                                        int position, Long clientId, String clientName) {
    }

    private final WaitlistRepository waitlist;
    private final BookingManager bookingManager;
    private final BookingRepository bookings;
    private final GymClassRepository classes;
    private final ScheduleService schedule;
    private final MembershipService memberships;
    private final ActivityEventService activity;

    public WaitlistService(WaitlistRepository waitlist, BookingManager bookingManager, BookingRepository bookings,
                           GymClassRepository classes, ScheduleService schedule, MembershipService memberships,
                           ActivityEventService activity) {
        this.waitlist = waitlist;
        this.bookingManager = bookingManager;
        this.bookings = bookings;
        this.classes = classes;
        this.schedule = schedule;
        this.memberships = memberships;
        this.activity = activity;
    }

    /** Apunta al socio a la lista de una sesión completa. */
    @Transactional
    public WaitlistEntryResponse join(User client, Long classId, LocalDateTime startTime) {
        if (classId == null || startTime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debes indicar la sesión");
        }
        if (!startTime.isAfter(LocalDateTime.now().plusHours(BookingManager.LATE_CANCEL_HOURS))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Falta menos de " + BookingManager.LATE_CANCEL_HOURS + " horas: si se libera una plaza, será para quien la reserve antes");
        }
        GymClass gymClass = classes.findByIdAndActiveTrue(classId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "La clase no existe o no está disponible"));
        ClassSlot slot = bookingManager.slotFor(classId, startTime);
        LocalDateTime endTime = startTime.plusMinutes(gymClass.getDurationMinutes());
        schedule.validateSession(startTime, endTime);

        if (bookings.countBooked(classId, startTime, BookingManager.ACTIVE_STATUSES) < slot.getCapacity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Aún quedan plazas: resérvala directamente");
        }
        if (bookings.clientHasOverlap(client.getId(), startTime, endTime, BookingManager.ACTIVE_STATUSES, null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes una clase reservada a esa hora");
        }
        if (waitlist.existsByClient_IdAndGymClass_IdAndStartTime(client.getId(), classId, startTime)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya estás en la lista de espera de esta sesión");
        }
        memberships.checkCanBook(client, startTime);

        WaitlistEntry entry = new WaitlistEntry();
        entry.setClient(client);
        entry.setGymClass(gymClass);
        entry.setStartTime(startTime);
        WaitlistEntry saved = waitlist.save(entry);
        return toResponse(saved, position(saved));
    }

    /** Sale de la lista (el propio socio o el administrador). */
    @Transactional
    public WaitlistEntryResponse leave(Long entryId, User user, boolean admin) {
        WaitlistEntry entry = waitlist.findById(entryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No estás en esa lista de espera"));
        if (!admin && !entry.getClient().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Esta espera no es tuya");
        }
        WaitlistEntryResponse response = toResponse(entry, 0);
        waitlist.delete(entry);
        return response;
    }

    /** Las esperas del socio en sesiones futuras, con su puesto en cada cola. */
    @Transactional(readOnly = true)
    public List<WaitlistEntryResponse> forClient(Long clientId) {
        return waitlist.findUpcomingByClient(clientId, LocalDateTime.now()).stream()
                .map(entry -> toResponse(entry, position(entry)))
                .toList();
    }

    /** Todas las esperas de sesiones futuras, en orden de cola dentro de cada sesión. */
    @Transactional(readOnly = true)
    public List<WaitlistEntryResponse> upcoming() {
        Map<String, Integer> seen = new HashMap<>();
        List<WaitlistEntryResponse> result = new ArrayList<>();
        for (WaitlistEntry entry : waitlist.findUpcoming(LocalDateTime.now())) {
            String session = entry.getGymClass().getId() + "@" + entry.getStartTime();
            int position = seen.merge(session, 1, Integer::sum);
            result.add(toResponse(entry, position));
        }
        return result;
    }

    /** Si el socio reserva por su cuenta una sesión en la que esperaba, sale de la lista. */
    @Transactional
    public void removeIfWaiting(Long clientId, Long classId, LocalDateTime startTime) {
        waitlist.findByClient_IdAndGymClass_IdAndStartTime(clientId, classId, startTime).ifPresent(waitlist::delete);
    }

    /**
     * Se ha liberado una plaza: la recibe el primero de la cola que pueda reservarla.
     * Sin transacción propia a propósito: cada intento de reserva va en la suya, así un
     * socio que no puede (plan agotado, otra clase a esa hora…) no deshace la cancelación
     * que liberó la plaza; ese socio sale de la lista y se prueba con el siguiente.
     */
    public Optional<Booking> promoteNext(Long classId, LocalDateTime startTime) {
        if (classId == null || startTime == null
                || !startTime.isAfter(LocalDateTime.now().plusHours(BookingManager.LATE_CANCEL_HOURS))) {
            return Optional.empty();
        }
        for (WaitlistEntry entry : waitlist.findQueue(classId, startTime)) {
            User client = entry.getClient();
            String session = entry.getGymClass().getName() + " del " + startTime.format(WHEN);
            try {
                Booking booking = bookingManager.createBooking(client.getId(), classId, startTime, null);
                waitlist.deleteById(entry.getId());
                activity.record("WAITLIST_PROMOTED",
                        client.getName() + " entra en " + session + " desde la lista de espera", booking, client);
                return Optional.of(booking);
            } catch (ResponseStatusException e) {
                if (e.getStatusCode() == HttpStatus.CONFLICT && "La clase está completa. Elige otra sesión".equals(e.getReason())) {
                    // Otro socio ha cogido la plaza mientras tanto: la cola se queda como está.
                    return Optional.empty();
                }
                waitlist.deleteById(entry.getId());
                activity.record("WAITLIST_SKIPPED",
                        client.getName() + " sale de la lista de espera de " + session + ": " + e.getReason(), null, client);
            }
        }
        return Optional.empty();
    }

    private int position(WaitlistEntry entry) {
        return (int) waitlist.countAhead(entry.getGymClass().getId(), entry.getStartTime(), entry.getCreatedAt(), entry.getId()) + 1;
    }

    private static WaitlistEntryResponse toResponse(WaitlistEntry entry, int position) {
        return new WaitlistEntryResponse(entry.getId(), entry.getGymClass().getId(), entry.getGymClass().getName(),
                entry.getStartTime(), position, entry.getClient().getId(), entry.getClient().getName());
    }
}
