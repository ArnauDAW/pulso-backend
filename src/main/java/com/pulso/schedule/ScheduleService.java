package com.pulso.schedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Horario del gimnasio: horario de apertura de cada día de la semana (informativo),
 * días cerrados (festivos, vacaciones) y horas suspendidas por el administrador
 * (las sesiones que caen dentro quedan suspendidas). Al suspender, las reservas ya
 * hechas se cancelan solas y no gastan clase del plan del socio.
 */
@Service
public class ScheduleService {

    /** Horario inicial del gimnasio: de lunes a viernes 07:00–22:30, sábado y domingo 09:00–14:00. */
    static final Map<Integer, OpeningHours> DEFAULTS = Map.of(
            1, weekday(1), 2, weekday(2), 3, weekday(3), 4, weekday(4), 5, weekday(5),
            6, weekend(6), 7, weekend(7));

    private final OpeningHoursRepository hoursRepository;
    private final ClosedPeriodRepository closedRepository;
    private final BlockedSlotRepository blockedRepository;
    private final BookingRepository bookingRepository;
    private final com.pulso.waitlist.WaitlistRepository waitlistRepository;
    private final ActivityEventService activity;

    public ScheduleService(
            OpeningHoursRepository hoursRepository,
            ClosedPeriodRepository closedRepository,
            BlockedSlotRepository blockedRepository,
            BookingRepository bookingRepository,
            ActivityEventService activity,
            com.pulso.waitlist.WaitlistRepository waitlistRepository) {
        this.hoursRepository = hoursRepository;
        this.closedRepository = closedRepository;
        this.blockedRepository = blockedRepository;
        this.bookingRepository = bookingRepository;
        this.activity = activity;
        this.waitlistRepository = waitlistRepository;
    }

    /** Lo que se ha añadido y cuántas reservas se han cancelado por la suspensión. */
    public record Suspension<T>(T value, int cancelledBookings) {
    }

    /** Turno de apertura: [start, end). */
    public record Period(LocalTime start, LocalTime end) {
    }

    /** La primera vez se guarda el horario inicial para poder editarlo desde el panel. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedDefaults() {
        if (hoursRepository.count() == 0) {
            for (int day = 1; day <= 7; day++) {
                OpeningHours d = DEFAULTS.get(day);
                hoursRepository.save(new OpeningHours(day, d.getMorningStart(), d.getMorningEnd(),
                        d.getAfternoonStart(), d.getAfternoonEnd()));
            }
        }
    }

    /** Horario semanal completo (lunes a domingo). */
    @Transactional(readOnly = true)
    public List<OpeningHours> weeklyHours() {
        List<OpeningHours> result = new ArrayList<>();
        for (int day = 1; day <= 7; day++) {
            result.add(hoursFor(day));
        }
        return result;
    }

    /** Día cerrado por festivo o vacaciones, si lo está. */
    @Transactional(readOnly = true)
    public Optional<ClosedPeriod> closureFor(LocalDate date) {
        return closedRepository.findCovering(date).stream().findFirst();
    }

    /** Turnos en que se abre ese día (vacío si cierra). */
    @Transactional(readOnly = true)
    public List<Period> periodsFor(LocalDate date) {
        if (closureFor(date).isPresent()) {
            return List.of();
        }
        OpeningHours hours = hoursFor(date.getDayOfWeek().getValue());
        List<Period> periods = new ArrayList<>(2);
        if (isOpen(hours.getMorningStart(), hours.getMorningEnd())) {
            periods.add(new Period(hours.getMorningStart(), hours.getMorningEnd()));
        }
        if (isOpen(hours.getAfternoonStart(), hours.getAfternoonEnd())) {
            periods.add(new Period(hours.getAfternoonStart(), hours.getAfternoonEnd()));
        }
        return periods;
    }

    @Transactional(readOnly = true)
    public List<BlockedSlot> blockedSlotsFor(LocalDate date) {
        return blockedRepository.findOverlapping(date.atStartOfDay(), date.plusDays(1).atStartOfDay());
    }

    /**
     * Comprueba que se puede reservar una sesión que va de {@code start} a {@code end}:
     * el gimnasio no está cerrado ese día y la sesión no cae en unas horas bloqueadas
     * (clase suspendida). Que la clase exista en el horario lo comprueba la reserva.
     */
    @Transactional(readOnly = true)
    public void validateSession(LocalDateTime start, LocalDateTime end) {
        Optional<ClosedPeriod> closure = closureFor(start.toLocalDate());
        if (closure.isPresent()) {
            String reason = closure.get().getReason();
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El gimnasio está cerrado ese día" + (reason == null || reason.isBlank() ? "" : " (" + reason + ")"));
        }

        if (!blockedRepository.findOverlapping(start, end).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esa sesión está suspendida. Elige otra");
        }
    }

    /** La sesión cae en un día cerrado o en horas bloqueadas. */
    @Transactional(readOnly = true)
    public boolean isSuspended(LocalDateTime start, LocalDateTime end) {
        return closureFor(start.toLocalDate()).isPresent()
                || !blockedRepository.findOverlapping(start, end).isEmpty();
    }

    // ----- Edición desde el panel -----

    @Transactional
    public List<OpeningHours> updateWeeklyHours(List<OpeningHours> days) {
        for (OpeningHours day : days) {
            if (day.getDayOfWeek() < 1 || day.getDayOfWeek() > 7) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Día de la semana no válido");
            }
            checkShift(day.getMorningStart(), day.getMorningEnd(), "mañana", day.getDayOfWeek());
            checkShift(day.getAfternoonStart(), day.getAfternoonEnd(), "tarde", day.getDayOfWeek());
            if (isOpen(day.getMorningStart(), day.getMorningEnd())
                    && isOpen(day.getAfternoonStart(), day.getAfternoonEnd())
                    && day.getAfternoonStart().isBefore(day.getMorningEnd())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El turno de tarde de " + dayName(day.getDayOfWeek()) + " empieza antes de que acabe el de mañana");
            }

            OpeningHours stored = hoursRepository.findByDayOfWeek(day.getDayOfWeek())
                    .orElseGet(() -> new OpeningHours(day.getDayOfWeek(), null, null, null, null));
            stored.setMorningStart(day.getMorningStart());
            stored.setMorningEnd(day.getMorningEnd());
            stored.setAfternoonStart(day.getAfternoonStart());
            stored.setAfternoonEnd(day.getAfternoonEnd());
            hoursRepository.save(stored);
        }
        return weeklyHours();
    }

    @Transactional(readOnly = true)
    public List<ClosedPeriod> upcomingClosures(LocalDate from) {
        return closedRepository.findByEndDateGreaterThanEqualOrderByStartDateAsc(from);
    }

    @Transactional
    public Suspension<ClosedPeriod> addClosure(LocalDate startDate, LocalDate endDate, String reason) {
        if (startDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica el primer día de cierre");
        }
        LocalDate end = endDate == null ? startDate : endDate;
        if (end.isBefore(startDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El último día no puede ser anterior al primero");
        }
        ClosedPeriod closure = new ClosedPeriod();
        closure.setStartDate(startDate);
        closure.setEndDate(end);
        closure.setReason(reason == null || reason.isBlank() ? null : reason.trim());
        ClosedPeriod saved = closedRepository.save(closure);
        int cancelled = cancelBookingsBetween(startDate.atStartOfDay(), end.plusDays(1).atStartOfDay(), closure.getReason());
        return new Suspension<>(saved, cancelled);
    }

    @Transactional
    public void deleteClosure(Long id) {
        closedRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<BlockedSlot> upcomingBlockedSlots(LocalDateTime from) {
        return blockedRepository.findByEndTimeGreaterThanOrderByStartTimeAsc(from);
    }

    @Transactional
    public Suspension<BlockedSlot> addBlockedSlot(LocalDateTime start, LocalDateTime end, String reason) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La hora de fin tiene que ser posterior a la de inicio");
        }
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Suspende las horas de un solo día; para días enteros usa «Días cerrados»");
        }
        BlockedSlot slot = new BlockedSlot();
        slot.setStartTime(start);
        slot.setEndTime(end);
        slot.setReason(reason == null || reason.isBlank() ? null : reason.trim());
        BlockedSlot saved = blockedRepository.save(slot);
        return new Suspension<>(saved, cancelBookingsBetween(start, end, slot.getReason()));
    }

    /**
     * Cancela las reservas confirmadas de las sesiones que quedan suspendidas y aún no han
     * empezado. Se marcan como canceladas por el gimnasio: no cuentan en el plan del socio.
     */
    private int cancelBookingsBetween(LocalDateTime from, LocalDateTime to, String reason) {
        // Las sesiones suspendidas tampoco tienen lista de espera
        waitlistRepository.deleteBetween(from, to);

        List<Booking> affected = bookingRepository
                .findByStatusAndStartTimeLessThanAndEndTimeGreaterThanAndStartTimeGreaterThan(
                        BookingStatus.CONFIRMED, to, from, LocalDateTime.now());
        for (Booking booking : affected) {
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancelledByGym(true);
            booking.setLateCancellation(false);
            bookingRepository.save(booking);
            activity.record("BOOKING_SUSPENDED",
                    "La reserva #" + booking.getId() + " (" + booking.getClient().getName() + ", "
                            + booking.getGymClass().getName() + ") se ha cancelado porque el gimnasio suspendió la sesión"
                            + (reason == null ? "" : ": " + reason),
                    booking, null);
        }
        return affected.size();
    }

    @Transactional
    public void deleteBlockedSlot(Long id) {
        blockedRepository.deleteById(id);
    }

    // ----- Utilidades -----

    private OpeningHours hoursFor(int dayOfWeek) {
        return hoursRepository.findByDayOfWeek(dayOfWeek).orElse(DEFAULTS.get(dayOfWeek));
    }

    private static boolean isOpen(LocalTime start, LocalTime end) {
        return start != null && end != null && end.isAfter(start);
    }

    private static void checkShift(LocalTime start, LocalTime end, String name, int day) {
        if ((start == null) != (end == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Completa el inicio y el fin del turno de " + name + " del " + dayName(day));
        }
        if (start != null && !end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El turno de " + name + " del " + dayName(day) + " termina antes de empezar");
        }
    }

    static String dayName(int day) {
        return List.of("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo").get(day - 1);
    }

    private static OpeningHours weekday(int day) {
        return new OpeningHours(day, LocalTime.of(7, 0), LocalTime.of(15, 0), LocalTime.of(15, 0), LocalTime.of(22, 30));
    }

    private static OpeningHours weekend(int day) {
        return new OpeningHours(day, LocalTime.of(9, 0), LocalTime.of(14, 0), null, null);
    }

}
