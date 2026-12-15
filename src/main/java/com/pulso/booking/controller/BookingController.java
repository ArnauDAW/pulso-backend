package com.pulso.booking.controller;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.dto.AdminBookingRequest;
import com.pulso.booking.dto.BookingRequest;
import com.pulso.booking.dto.BookingResponse;
import com.pulso.booking.dto.RatingRequest;
import com.pulso.booking.dto.RescheduleRequest;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.service.BookingManager;
import com.pulso.booking.service.PrivateSessionService;
import com.pulso.user.entity.Role;
import com.pulso.waitlist.WaitlistService;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import jakarta.validation.Valid;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Reservas de clases (socio y administrador). */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingManager bookingManager;
    private final UserRepository userRepository;
    private final ActivityEventService activityEventService;
    private final PrivateSessionService privateSessions;
    private final WaitlistService waitlist;

    /** Petición de clase particular: actividad, hora elegida y notas para el monitor. */
    public record PrivateBookingRequest(
            @jakarta.validation.constraints.NotNull(message = "Elige la actividad") Long classId,
            @jakarta.validation.constraints.NotNull(message = "Elige la hora") LocalDateTime startTime,
            @jakarta.validation.constraints.Size(max = 500) String notes) {
    }

    public BookingController(BookingManager bookingManager, UserRepository userRepository,
                                 ActivityEventService activityEventService, PrivateSessionService privateSessions,
                                 WaitlistService waitlist) {
        this.bookingManager = bookingManager;
        this.userRepository = userRepository;
        this.activityEventService = activityEventService;
        this.privateSessions = privateSessions;
        this.waitlist = waitlist;
    }

    /** Una plaza que queda libre en una sesión del horario pasa al primero de la lista de espera. */
    private void freeSeat(Booking booking, LocalDateTime startTime) {
        if (!booking.isPrivateSession()) {
            waitlist.promoteNext(booking.getGymClass().getId(), startTime);
        }
    }

    /** Actividades que se pueden pedir como clase particular, con sus monitores. */
    @GetMapping("/private/activities")
    public List<PrivateSessionService.Activity> privateActivities() {
        return privateSessions.activities();
    }

    /** Horas libres de esa actividad ese día. */
    @GetMapping("/private/free")
    public List<PrivateSessionService.FreeTime> privateFreeTimes(@RequestParam Long classId, @RequestParam LocalDate date) {
        return privateSessions.freeTimes(classId, date);
    }

    /** El socio reserva una clase particular a la hora que ha elegido. */
    @PostMapping("/private")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createPrivate(@Valid @RequestBody PrivateBookingRequest request, Authentication authentication) {
        User currentUser = getCurrentUser(authentication);
        if (currentUser.getRole() != Role.CLIENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los socios pueden reservar");
        }
        Booking booking = privateSessions.book(currentUser.getId(), request.classId(), request.startTime(), request.notes());
        activityEventService.record("BOOKING_CREATED",
                "Clase particular pedida por " + currentUser.getName() + ": " + booking.getGymClass().getName()
                        + " con " + booking.getCoach(),
                booking, currentUser);
        return BookingResponse.fromEntity(booking);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse create(@Valid @RequestBody BookingRequest request, Authentication authentication) {
        User currentUser = getCurrentUser(authentication);
        if (currentUser.getRole() != Role.CLIENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los socios pueden reservar");
        }

        Booking booking = bookingManager.createBooking(currentUser.getId(), request.classId(),
                request.startTime(), request.notes());
        waitlist.removeIfWaiting(currentUser.getId(), request.classId(), request.startTime());

        activityEventService.record("BOOKING_CREATED",
                "Nueva reserva web de " + currentUser.getName() + ": " + booking.getGymClass().getName(),
                booking, currentUser);

        return BookingResponse.fromEntity(booking);
    }

    @PostMapping("/admin")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createAdminBooking(@Valid @RequestBody AdminBookingRequest request,
                                                      Authentication authentication) {
        requireAdmin(authentication);
        Booking booking = bookingManager.createAdminBooking(request.clientId(), request.classId(),
                request.startTime(), request.notes());
        waitlist.removeIfWaiting(request.clientId(), request.classId(), request.startTime());

        activityEventService.record("BOOKING_CREATED_IN_PERSON",
                "Reserva en recepción para " + booking.getClient().getName() + ": " + booking.getGymClass().getName(),
                booking, getCurrentUser(authentication));

        return BookingResponse.fromEntity(booking);
    }

    /** Clase particular apuntada en recepción para un socio, a una hora libre de un monitor. */
    @PostMapping("/admin/private")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createAdminPrivate(@Valid @RequestBody AdminBookingRequest request,
                                              Authentication authentication) {
        requireAdmin(authentication);
        Booking booking = privateSessions.book(request.clientId(), request.classId(), request.startTime(),
                request.notes(), true);
        activityEventService.record("BOOKING_CREATED_IN_PERSON",
                "Clase particular en recepción para " + booking.getClient().getName() + ": "
                        + booking.getGymClass().getName() + " con " + booking.getCoach(),
                booking, getCurrentUser(authentication));
        return BookingResponse.fromEntity(booking);
    }

    @GetMapping("/my")
    public List<BookingResponse> findMyBookings(Authentication authentication) {
        User currentUser = getCurrentUser(authentication);
        return bookingManager.findBookingsByClient(currentUser.getId())
                .stream().map(BookingResponse::fromEntity).toList();
    }

    /** Reservas para el panel; con from/to (incluidos) solo las de ese intervalo. */
    @GetMapping
    public List<BookingResponse> findAll(@RequestParam(required = false) LocalDate from,
                                             @RequestParam(required = false) LocalDate to,
                                             Authentication authentication) {
        requireAdmin(authentication);
        List<Booking> bookings = from == null && to == null
                ? bookingManager.findAllBookings()
                : bookingManager.findBookingsBetween(from, to);
        return bookings.stream().map(BookingResponse::fromEntity).toList();
    }

    public record AttendanceRequest(@jakarta.validation.constraints.NotNull Boolean going) {
    }

    /** El socio dice si va a una sesión de su grupo de entreno. */
    @PatchMapping("/{id}/attendance")
    public BookingResponse answerAttendance(@PathVariable Long id, @Valid @RequestBody AttendanceRequest request,
                                            Authentication authentication) {
        User currentUser = getCurrentUser(authentication);
        Booking booking = bookingManager.answerAttendance(id, currentUser.getId(), request.going());
        activityEventService.record(request.going() ? "GROUP_ATTENDANCE_YES" : "GROUP_ATTENDANCE_NO",
                currentUser.getName() + (request.going() ? " confirma que va a " : " no irá a ")
                        + booking.getGymClass().getName() + " con el grupo «" + booking.getGroup().getName() + "»",
                booking, currentUser);
        if (!request.going()) {
            freeSeat(booking, booking.getStartTime());
        }
        return BookingResponse.fromEntity(booking);
    }

    @PatchMapping("/{id}/cancel")
    public BookingResponse cancel(@PathVariable Long id, Authentication authentication) {
        User currentUser = getCurrentUser(authentication);
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;
        Booking booking = bookingManager.cancelBooking(id, currentUser.getId(), isAdmin);

        activityEventService.record(isAdmin ? "BOOKING_CANCELLED_BY_ADMIN" : "BOOKING_CANCELLED_BY_CLIENT",
                "Reserva #" + booking.getId() + " cancelada", booking, currentUser);
        freeSeat(booking, booking.getStartTime());

        return BookingResponse.fromEntity(booking);
    }

    @PatchMapping("/{id}/reschedule")
    public BookingResponse reschedule(@PathVariable Long id, @Valid @RequestBody RescheduleRequest request,
                                          Authentication authentication) {
        User currentUser = getCurrentUser(authentication);
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;

        LocalDateTime previousStart = bookingManager.findStartTime(id);
        Booking booking = bookingManager.rescheduleBooking(id, request.startTime(), currentUser.getId(), isAdmin);

        if (!booking.getStartTime().equals(previousStart)) {
            activityEventService.record(
                    isAdmin ? "BOOKING_RESCHEDULED_BY_ADMIN" : "BOOKING_RESCHEDULED_BY_CLIENT",
                    "Reserva #" + booking.getId() + " movida al " + booking.getStartTime().toLocalDate()
                            + " a las " + booking.getStartTime().toLocalTime(),
                    booking, currentUser);
            freeSeat(booking, previousStart);
        }
        return BookingResponse.fromEntity(booking);
    }

    @PatchMapping("/{id}/complete")
    public BookingResponse complete(@PathVariable Long id, Authentication authentication) {
        return close(id, BookingStatus.COMPLETED, authentication);
    }

    @PatchMapping("/{id}/no-show")
    public BookingResponse noShow(@PathVariable Long id, Authentication authentication) {
        return close(id, BookingStatus.NO_SHOW, authentication);
    }

    private BookingResponse close(Long id, BookingStatus result, Authentication authentication) {
        requireAdmin(authentication);
        Booking booking = bookingManager.closeBooking(id, result);

        activityEventService.record(
                result == BookingStatus.COMPLETED ? "BOOKING_COMPLETED_BY_ADMIN" : "BOOKING_NO_SHOW",
                result == BookingStatus.COMPLETED
                        ? "Reserva #" + booking.getId() + " marcada como asistida"
                        : "Reserva #" + booking.getId() + ": " + booking.getClient().getName() + " no vino",
                booking, getCurrentUser(authentication));

        return BookingResponse.fromEntity(booking);
    }

    /** Valoración del socio (1–5) de una clase a la que asistió. */
    @PatchMapping("/{id}/rating")
    public BookingResponse rate(@PathVariable Long id, @Valid @RequestBody RatingRequest request,
                                    Authentication authentication) {
        User currentUser = getCurrentUser(authentication);
        Booking booking = bookingManager.rate(id, currentUser.getId(), request.rating());

        activityEventService.record("BOOKING_RATED",
                currentUser.getName() + " ha valorado " + booking.getGymClass().getName()
                        + " con " + request.rating() + "/5",
                booking, currentUser);

        return BookingResponse.fromEntity(booking);
    }

    private User getCurrentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Debes iniciar sesión");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No se ha encontrado el usuario"));
    }

    private void requireAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getAuthorities().stream().noneMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo el administrador puede hacer esta operación");
        }
    }
}
