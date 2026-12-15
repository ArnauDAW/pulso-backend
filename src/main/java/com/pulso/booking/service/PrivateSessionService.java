package com.pulso.booking.service;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.gymclass.repository.GymClassRepository;
import com.pulso.schedule.ClassSlot;
import com.pulso.schedule.ClassSlotRepository;
import com.pulso.schedule.OpeningHours;
import com.pulso.schedule.OpeningHoursRepository;
import com.pulso.schedule.ScheduleService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Clases particulares a la carta: el socio elige la actividad, el día y una hora libre.
 * Una hora está libre si el gimnasio abre, no está suspendida y algún monitor de esa actividad
 * no da otra clase ni tiene otra particular en ese rato.
 */
@Service
public class PrivateSessionService {

    /** Las horas se ofrecen cada media hora. */
    public static final int STEP_MINUTES = 30;
    /** Con al menos 2 horas de antelación, para que el monitor se entere. */
    public static final int MIN_NOTICE_HOURS = 2;
    /** Hasta 3 semanas vista. */
    public static final int MAX_DAYS_AHEAD = 21;

    public record Activity(Long classId, String className, String category, int durationMinutes,
                           List<String> coaches) {
    }

    public record FreeTime(LocalTime time, String coach) {
    }

    private final GymClassRepository classes;
    private final ClassSlotRepository slots;
    private final OpeningHoursRepository openingHours;
    private final BookingRepository bookings;
    private final ScheduleService schedule;
    private final BookingManager bookingManager;

    public PrivateSessionService(GymClassRepository classes, ClassSlotRepository slots,
                                 OpeningHoursRepository openingHours, BookingRepository bookings,
                                 ScheduleService schedule, BookingManager bookingManager) {
        this.classes = classes;
        this.slots = slots;
        this.openingHours = openingHours;
        this.bookings = bookings;
        this.schedule = schedule;
        this.bookingManager = bookingManager;
    }

    /** Actividades que se pueden pedir en particular: las activas que tienen algún monitor. */
    @Transactional(readOnly = true)
    public List<Activity> activities() {
        Map<Long, TreeSet<String>> coaches = new TreeMap<>();
        Map<Long, GymClass> byId = new TreeMap<>();
        for (ClassSlot slot : slots.findByActiveTrueOrderByDayOfWeekAscStartTimeAsc()) {
            GymClass gymClass = slot.getGymClass();
            if (!gymClass.isActive() || slot.getCoach() == null || slot.getCoach().isBlank()) continue;
            byId.put(gymClass.getId(), gymClass);
            coaches.computeIfAbsent(gymClass.getId(), id -> new TreeSet<>()).add(slot.getCoach().trim());
        }
        return byId.values().stream()
                .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                .map(c -> new Activity(c.getId(), c.getName(), c.getCategoryName(), c.getDurationMinutes(),
                        List.copyOf(coaches.get(c.getId()))))
                .toList();
    }

    /** Horas libres de esa actividad ese día, cada una con el monitor que la daría. */
    @Transactional(readOnly = true)
    public List<FreeTime> freeTimes(Long classId, LocalDate date) {
        GymClass gymClass = classes.findByIdAndActiveTrue(classId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "La actividad no existe o no está disponible"));
        List<String> coaches = slots.findByGymClass_IdAndActiveTrue(classId).stream()
                .map(ClassSlot::getCoach).filter(c -> c != null && !c.isBlank()).map(String::trim)
                .distinct().sorted().toList();
        LocalDateTime now = LocalDateTime.now();
        if (coaches.isEmpty() || date == null || date.isBefore(now.toLocalDate())
                || date.isAfter(now.toLocalDate().plusDays(MAX_DAYS_AHEAD))) {
            return List.of();
        }

        int duration = gymClass.getDurationMinutes();
        OpeningHours hours = openingHours.findByDayOfWeek(date.getDayOfWeek().getValue()).orElse(null);
        if (hours == null) return List.of();
        List<ClassSlot> daySlots = slots.findByDayOfWeekAndActiveTrueOrderByStartTimeAsc(date.getDayOfWeek().getValue());
        List<Booking> dayPrivates = bookings.findPrivateOverlapping(date.atStartOfDay(), date.plusDays(1).atStartOfDay(),
                BookingManager.ACTIVE_STATUSES);
        LocalDateTime earliest = now.plusHours(MIN_NOTICE_HOURS);

        List<FreeTime> free = new ArrayList<>();
        for (LocalTime[] shift : new LocalTime[][] {
                { hours.getMorningStart(), hours.getMorningEnd() },
                { hours.getAfternoonStart(), hours.getAfternoonEnd() } }) {
            if (shift[0] == null || shift[1] == null) continue;
            for (LocalTime t = shift[0]; !t.plusMinutes(duration).isAfter(shift[1]) && !t.isBefore(shift[0]);
                 t = t.plusMinutes(STEP_MINUTES)) {
                LocalDateTime start = date.atTime(t);
                LocalDateTime end = start.plusMinutes(duration);
                if (start.isBefore(earliest) || schedule.isSuspended(start, end)) continue;
                for (String coach : coaches) {
                    if (isFree(coach, start, end, daySlots, dayPrivates)) {
                        free.add(new FreeTime(t, coach));
                        break;
                    }
                }
                if (t.plusMinutes(STEP_MINUTES).isBefore(t)) break; // pasa de medianoche
            }
        }
        return free;
    }

    /** Reserva la clase particular si esa hora sigue libre. */
    @Transactional
    public Booking book(Long clientId, Long classId, LocalDateTime startTime, String notes) {
        return book(clientId, classId, startTime, notes, false);
    }

    /** Igual, pero desde recepción: el socio puede estar aún sin activar. */
    @Transactional
    public Booking book(Long clientId, Long classId, LocalDateTime startTime, String notes, boolean adminCreated) {
        if (startTime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige la hora");
        }
        FreeTime slot = freeTimes(classId, startTime.toLocalDate()).stream()
                .filter(f -> f.time().equals(startTime.toLocalTime()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Esa hora ya no está libre. Elige otra"));
        GymClass gymClass = classes.findByIdAndActiveTrue(classId).orElseThrow();
        return bookingManager.createPrivateBooking(clientId, adminCreated, gymClass, startTime, slot.coach(), notes);
    }

    /** El monitor no da otra clase ni tiene otra particular entre start y end. */
    private static boolean isFree(String coach, LocalDateTime start, LocalDateTime end,
                                  List<ClassSlot> daySlots, List<Booking> privates) {
        for (ClassSlot slot : daySlots) {
            if (slot.getCoach() == null || !slot.getCoach().trim().equalsIgnoreCase(coach)) continue;
            LocalDateTime s = start.toLocalDate().atTime(slot.getStartTime());
            LocalDateTime e = s.plusMinutes(slot.getGymClass().getDurationMinutes());
            if (s.isBefore(end) && e.isAfter(start)) return false;
        }
        for (Booking b : privates) {
            if (b.getCoach() != null && b.getCoach().equalsIgnoreCase(coach)
                    && b.getStartTime().isBefore(end) && b.getEndTime().isAfter(start)) return false;
        }
        return true;
    }
}
