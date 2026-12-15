package com.pulso.booking.service;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.gymclass.repository.GymClassRepository;
import com.pulso.schedule.ClassSlot;
import com.pulso.schedule.ClassSlotRepository;
import com.pulso.schedule.ScheduleService;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Reservas de plazas en las clases. Una reserva es válida si la clase se da ese
 * día de la semana a esa hora (horario semanal), el gimnasio no está cerrado,
 * quedan plazas y el socio no tiene otra clase a la misma hora.
 */
@Service
public class BookingManager {

    /** Estados que ocupan plaza. */
    public static final List<BookingStatus> ACTIVE_STATUSES = List.of(BookingStatus.CONFIRMED);

    /** Cancelar con menos horas que estas es una cancelación tardía: la clase cuenta en el plan. */
    public static final int LATE_CANCEL_HOURS = 2;

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final GymClassRepository gymClassRepository;
    private final ClassSlotRepository slotRepository;
    private final ScheduleService scheduleService;
    private final com.pulso.membership.MembershipService memberships;

    public BookingManager(
            BookingRepository bookingRepository,
            UserRepository userRepository,
            GymClassRepository gymClassRepository,
            ClassSlotRepository slotRepository,
            ScheduleService scheduleService,
            com.pulso.membership.MembershipService memberships) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.gymClassRepository = gymClassRepository;
        this.slotRepository = slotRepository;
        this.scheduleService = scheduleService;
        this.memberships = memberships;
    }

    /** Reserva de un socio desde la web (cuenta activa y verificada). */
    @Transactional
    public Booking createBooking(Long clientId, Long classId, LocalDateTime startTime,
                                 String notes) {
        return create(clientId, classId, startTime, notes, false);
    }

    /** Reserva hecha por el administrador en recepción: vale también una sesión de hoy ya empezada. */
    @Transactional
    public Booking createAdminBooking(Long clientId, Long classId, LocalDateTime startTime, String notes) {
        return create(clientId, classId, startTime, notes, true);
    }

    private Booking create(Long clientId, Long classId, LocalDateTime startTime, String notes,
                           boolean adminCreated) {
        if (startTime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debes indicar la sesión");
        }

        LocalDateTime now = LocalDateTime.now();
        if (adminCreated) {
            if (startTime.toLocalDate().isBefore(now.toLocalDate())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La sesión tiene que ser de hoy o de un día posterior");
            }
        } else if (!startTime.isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La sesión ya ha empezado");
        }

        User client = bookableClient(clientId, adminCreated);

        GymClass gymClass = gymClassRepository.findByIdAndActiveTrue(classId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "La clase no existe o no está disponible"));

        ClassSlot slot = findSlot(gymClass.getId(), startTime);
        if (!adminCreated) {
            memberships.checkCanBook(client, startTime);
        }
        LocalDateTime endTime = startTime.plusMinutes(gymClass.getDurationMinutes());
        validateSession(slot, client.getId(), startTime, endTime, null);

        Booking booking = new Booking();
        booking.setClient(client);
        booking.setGymClass(gymClass);
        booking.setSlot(slot);
        booking.setStartTime(startTime);
        booking.setEndTime(endTime);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setNotes(normalizeNotes(notes));
        return bookingRepository.save(booking);
    }

    /**
     * Plaza de un socio de un grupo de entreno en una sesión del horario. Valen las mismas
     * reglas que en recepción (plazas, cierre, otra clase a la misma hora); no cuenta el
     * límite del plan porque el grupo lo organiza el gimnasio.
     */
    @Transactional
    public Booking createGroupBooking(com.pulso.group.TrainingGroup group, Long clientId, ClassSlot slot,
                                      LocalDateTime startTime) {
        if (!startTime.isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La sesión ya ha empezado");
        }
        Booking booking = create(clientId, slot.getGymClass().getId(), startTime, null, true);
        booking.setGroup(group);
        return bookingRepository.save(booking);
    }

    /**
     * El socio dice si va a una sesión de su grupo. «No voy» libera la plaza (con la misma
     * regla de 2 horas que cancelar); si cambia de idea y aún hay sitio, la recupera.
     */
    @Transactional
    public Booking answerAttendance(Long bookingId, Long clientId, boolean going) {
        Booking booking = find(bookingId);
        if (!booking.getClient().getId().equals(clientId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Esta reserva no es tuya");
        }
        if (booking.getGroup() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se confirma la asistencia en las sesiones de un grupo");
        }
        if (!booking.getStartTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La sesión ya ha empezado");
        }
        if (!going) {
            if (booking.getStatus() == BookingStatus.CONFIRMED) {
                cancelBooking(bookingId, clientId, false);
            }
            booking.setAttendanceConfirmed(false);
            return bookingRepository.save(booking);
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            if (booking.isCancelledByGym()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El gimnasio ha cancelado esta sesión");
            }
            validateSession(booking.getSlot(), clientId, booking.getStartTime(), booking.getEndTime(), booking.getId());
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setLateCancellation(false);
        } else if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta reserva ya está cerrada");
        }
        booking.setAttendanceConfirmed(true);
        return bookingRepository.save(booking);
    }

    /**
     * Clase particular a la carta: sin sesión del horario, con el monitor que ha quedado libre.
     * La disponibilidad (horario de apertura y agenda del monitor) la comprueba PrivateSessionService.
     */
    @Transactional
    public Booking createPrivateBooking(Long clientId, boolean adminCreated, GymClass gymClass, LocalDateTime startTime,
                                        String coach, String notes) {
        if (startTime == null || !startTime.isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige una hora futura");
        }
        User client = bookableClient(clientId, adminCreated);
        memberships.checkCanBook(client, startTime);
        LocalDateTime endTime = startTime.plusMinutes(gymClass.getDurationMinutes());
        scheduleService.validateSession(startTime, endTime);
        if (bookingRepository.clientHasOverlap(client.getId(), startTime, endTime, ACTIVE_STATUSES, null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes otra clase reservada a esa hora");
        }

        Booking booking = new Booking();
        booking.setClient(client);
        booking.setGymClass(gymClass);
        booking.setPrivateSession(true);
        booking.setCoach(coach);
        booking.setStartTime(startTime);
        booking.setEndTime(endTime);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setNotes(normalizeNotes(notes));
        return bookingRepository.save(booking);
    }

    /** Socio que puede reservar: existe, está activo (si reserva él) y no está bloqueado. */
    private User bookableClient(Long clientId, boolean adminCreated) {
        User client = userRepository.findById(clientId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado el socio"));

        if (!adminCreated && (!client.isActive() || !client.isEmailVerified() && client.getPassword() == null)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La cuenta no está activa o verificada");
        }
        if (client.isBlocked() || client.isDeleted()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, adminCreated
                    ? "Este socio está bloqueado o eliminado"
                    : "Tu cuenta está bloqueada. Habla con recepción.");
        }
        return client;
    }

    /** Hueco del horario semanal de esa clase en ese día de la semana y a esa hora. */
    /** La sesión del horario semanal de esa clase a esa hora (lista de espera). */
    @Transactional(readOnly = true)
    public ClassSlot slotFor(Long classId, LocalDateTime startTime) {
        return findSlot(classId, startTime);
    }

    private ClassSlot findSlot(Long classId, LocalDateTime startTime) {
        if (startTime.getSecond() != 0 || startTime.getNano() != 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La hora de la sesión no es válida");
        }
        return slotRepository.findFirstByGymClass_IdAndDayOfWeekAndStartTimeAndActiveTrue(
                        classId, startTime.getDayOfWeek().getValue(), startTime.toLocalTime())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Esa clase no se da ese día a esa hora"));
    }

    /** Gimnasio abierto, plazas libres y sin solaparse con otra reserva del socio. */
    private void validateSession(ClassSlot slot, Long clientId, LocalDateTime start, LocalDateTime end, Long excludeId) {
        scheduleService.validateSession(start, end);

        long booked = bookingRepository.countBooked(slot.getGymClass().getId(), start, ACTIVE_STATUSES);
        if (booked >= slot.getCapacity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La clase está completa. Elige otra sesión");
        }

        if (bookingRepository.clientHasOverlap(clientId, start, end, ACTIVE_STATUSES, excludeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes otra clase reservada a esa hora");
        }
    }

    @Transactional(readOnly = true)
    public BookingStatus findStatus(Long bookingId) {
        return find(bookingId).getStatus();
    }

    @Transactional(readOnly = true)
    public LocalDateTime findStartTime(Long bookingId) {
        return find(bookingId).getStartTime();
    }

    /** Pasa la reserva a otra sesión de la misma clase. */
    @Transactional
    public Booking rescheduleBooking(Long bookingId, LocalDateTime newStartTime,
                                             Long currentUserId, boolean isAdmin) {
        Booking booking = find(bookingId);

        if (!isAdmin && !booking.getClient().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes permiso para modificar esta reserva");
        }
        if (!ACTIVE_STATUSES.contains(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solo se pueden cambiar las reservas activas");
        }

        LocalDateTime now = LocalDateTime.now();
        if (!isAdmin && !booking.getStartTime().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede cambiar una clase que ya ha empezado");
        }
        if (newStartTime == null || !newStartTime.isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige una sesión futura");
        }
        if (newStartTime.equals(booking.getStartTime())) {
            return booking;
        }
        if (booking.isPrivateSession()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Una clase particular no se cambia de hora: cancélala y pide otra");
        }

        ClassSlot slot = findSlot(booking.getGymClass().getId(), newStartTime);
        LocalDateTime endTime = newStartTime.plusMinutes(booking.getGymClass().getDurationMinutes());
        validateSession(slot, booking.getClient().getId(), newStartTime, endTime, booking.getId());

        booking.setSlot(slot);
        booking.setStartTime(newStartTime);
        booking.setEndTime(endTime);
        return bookingRepository.save(booking);
    }

    @Transactional(readOnly = true)
    public List<Booking> findBookingsByClient(Long clientId) {
        if (!userRepository.existsById(clientId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado el socio");
        }
        return bookingRepository.findByClient_IdOrderByStartTimeDesc(clientId);
    }

    @Transactional(readOnly = true)
    public List<Booking> findAllBookings() {
        return bookingRepository.findAllByOrderByStartTimeAsc();
    }

    @Transactional(readOnly = true)
    public List<Booking> findBookingsBetween(LocalDate from, LocalDate to) {
        LocalDateTime start = from == null ? LocalDateTime.of(1970, 1, 1, 0, 0) : from.atStartOfDay();
        LocalDateTime end = to == null ? LocalDateTime.of(9999, 1, 1, 0, 0) : to.plusDays(1).atStartOfDay();
        if (!end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha final no puede ser anterior a la inicial");
        }
        return bookingRepository.findByStartTimeGreaterThanEqualAndStartTimeLessThan(start, end)
                .stream()
                .sorted(Comparator.comparing(Booking::getStartTime))
                .toList();
    }

    @Transactional
    public Booking cancelBooking(Long bookingId, Long currentUserId, boolean isAdmin) {
        Booking booking = find(bookingId);

        if (!isAdmin && !booking.getClient().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes permiso para cancelar esta reserva");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La reserva ya está cancelada");
        }
        if (booking.getStatus() == BookingStatus.COMPLETED || booking.getStatus() == BookingStatus.NO_SHOW) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta reserva ya está cerrada");
        }
        if (!isAdmin && !booking.getStartTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede cancelar una clase que ya ha empezado");
        }

        // La plaza se libera igualmente; solo cambia que la clase cuenta en el plan del socio.
        if (!isAdmin && booking.getStartTime().isBefore(LocalDateTime.now().plusHours(LATE_CANCEL_HOURS))) {
            booking.setLateCancellation(true);
        }
        booking.setStatus(BookingStatus.CANCELLED);
        return bookingRepository.save(booking);
    }

    /**
     * Cierra una reserva: el socio asistió (COMPLETED) o no vino (NO_SHOW).
     * Se puede corregir un cierre anterior (de asistió a no vino y al revés).
     */
    @Transactional
    public Booking closeBooking(Long bookingId, BookingStatus result) {
        if (result != BookingStatus.COMPLETED && result != BookingStatus.NO_SHOW) {
            throw new IllegalArgumentException("Resultado de cierre no válido: " + result);
        }

        Booking booking = find(bookingId);
        boolean correction = (booking.getStatus() == BookingStatus.COMPLETED && result == BookingStatus.NO_SHOW)
                || (booking.getStatus() == BookingStatus.NO_SHOW && result == BookingStatus.COMPLETED);

        if (!correction && !ACTIVE_STATUSES.contains(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta reserva ya está cerrada o cancelada");
        }

        LocalDateTime now = LocalDateTime.now();
        if (result == BookingStatus.COMPLETED && booking.getStartTime().toLocalDate().isAfter(now.toLocalDate())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solo se pueden completar las clases de hoy o anteriores");
        }
        if (result == BookingStatus.NO_SHOW && booking.getStartTime().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solo se puede marcar la falta cuando la clase ya ha empezado");
        }

        booking.setStatus(result);
        if (result == BookingStatus.NO_SHOW) {
            booking.setRating(null);
            booking.setRatedAt(null);
        }
        return bookingRepository.save(booking);
    }

    /** El socio valora de 1 a 5 una clase a la que asistió. Es un dato del recomendador. */
    @Transactional
    public Booking rate(Long bookingId, Long clientId, int rating) {
        Booking booking = find(bookingId);

        if (!booking.getClient().getId().equals(clientId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes valorar tus clases");
        }
        if (booking.getStatus() != BookingStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solo se pueden valorar las clases a las que has asistido");
        }
        if (rating < 1 || rating > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La valoración va de 1 a 5");
        }

        booking.setRating(rating);
        booking.setRatedAt(LocalDateTime.now());
        return bookingRepository.save(booking);
    }

    private Booking find(Long bookingId) {
        return bookingRepository.findWithDetailsById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado la reserva"));
    }

    private String normalizeNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return null;
        }
        String normalized = notes.trim();
        if (normalized.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las notas no pueden superar los 500 caracteres");
        }
        return normalized;
    }
}
