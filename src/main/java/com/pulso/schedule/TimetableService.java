package com.pulso.schedule;

import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.booking.service.BookingManager;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.gymclass.repository.GymClassRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Horario semanal de clases y sesiones concretas (una clase del horario en una fecha),
 * con las plazas que quedan libres.
 */
@Service
public class TimetableService {

    /** Una sesión que se puede reservar. */
    public record Session(
            Long slotId,
            Long classId,
            String className,
            String category,
            int intensity,
            String level,
            String coach,
            String room,
            LocalDateTime startTime,
            LocalDateTime endTime,
            int capacity,
            int booked,
            boolean suspended,
            String format) {

        public int free() {
            return Math.max(0, capacity - booked);
        }
    }

    private final ClassSlotRepository slotRepository;
    private final GymClassRepository classRepository;
    private final BookingRepository bookingRepository;
    private final ScheduleService scheduleService;

    public TimetableService(ClassSlotRepository slotRepository, GymClassRepository classRepository,
                            BookingRepository bookingRepository, ScheduleService scheduleService) {
        this.slotRepository = slotRepository;
        this.classRepository = classRepository;
        this.bookingRepository = bookingRepository;
        this.scheduleService = scheduleService;
    }

    @Transactional(readOnly = true)
    public List<ClassSlot> weeklySlots() {
        return slotRepository.findByActiveTrueOrderByDayOfWeekAscStartTimeAsc().stream()
                .filter(slot -> slot.getGymClass().isActive())
                .toList();
    }

    /**
     * Sesiones entre dos fechas (incluidas), con plazas ocupadas. Las que ya han
     * empezado no se incluyen si {@code onlyFuture}.
     */
    @Transactional(readOnly = true)
    public List<Session> sessionsBetween(LocalDate from, LocalDate to, boolean onlyFuture) {
        return sessionsBetween(from, to, onlyFuture, BookingManager.ACTIVE_STATUSES);
    }

    /** Ocupación de un hueco semanal en las últimas semanas. */
    public record SlotOccupancy(Long slotId, int sessions, double averageBooked, int capacity,
                                double occupancy, int attended, int noShows) {
    }

    /**
     * Ocupación media de cada hueco semanal en las últimas {@code weeks} semanas (hasta ayer).
     * Cuenta todas las plazas que se llegaron a ocupar: asistidas, no presentadas y aún por cerrar.
     * Las sesiones suspendidas (días de cierre) no cuentan.
     */
    @Transactional(readOnly = true)
    public List<SlotOccupancy> occupancy(int weeks) {
        LocalDate to = LocalDate.now().minusDays(1);
        LocalDate from = to.minusWeeks(weeks).plusDays(1);
        List<BookingStatus> taken = List.of(BookingStatus.CONFIRMED,
                BookingStatus.COMPLETED, BookingStatus.NO_SHOW);
        List<Session> past = sessionsBetween(from, to, false, taken).stream().filter(x -> !x.suspended()).toList();
        List<Session> noShows = sessionsBetween(from, to, false, List.of(BookingStatus.NO_SHOW));

        Map<Long, Integer> noShowBySlot = new HashMap<>();
        for (Session x : noShows) {
            noShowBySlot.merge(x.slotId(), x.booked(), Integer::sum);
        }
        Map<Long, List<Session>> bySlot = new HashMap<>();
        for (Session x : past) {
            bySlot.computeIfAbsent(x.slotId(), id -> new ArrayList<>()).add(x);
        }

        List<SlotOccupancy> result = new ArrayList<>();
        for (ClassSlot slot : weeklySlots()) {
            List<Session> list = bySlot.getOrDefault(slot.getId(), List.of());
            int total = list.stream().mapToInt(Session::booked).sum();
            int capacitySum = list.stream().mapToInt(Session::capacity).sum();
            int absent = noShowBySlot.getOrDefault(slot.getId(), 0);
            result.add(new SlotOccupancy(slot.getId(), list.size(),
                    list.isEmpty() ? 0 : (double) total / list.size(), slot.getCapacity(),
                    capacitySum == 0 ? 0 : (double) total / capacitySum, total - absent, absent));
        }
        return result;
    }

    private List<Session> sessionsBetween(LocalDate from, LocalDate to, boolean onlyFuture,
                                          List<BookingStatus> statuses) {
        if (to.isBefore(from)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha final no puede ser anterior a la inicial");
        }
        if (from.plusDays(62).isBefore(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pide como mucho dos meses de sesiones");
        }

        Map<String, Integer> booked = new HashMap<>();
        for (Object[] row : bookingRepository.countBookedBetween(
                from.atStartOfDay(), to.plusDays(1).atStartOfDay(), statuses)) {
            booked.put(key((Long) row[0], (LocalDateTime) row[1]), ((Number) row[2]).intValue());
        }

        List<ClassSlot> slots = weeklySlots();
        LocalDateTime now = LocalDateTime.now();
        List<Session> sessions = new ArrayList<>();

        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            int dow = date.getDayOfWeek().getValue();
            for (ClassSlot slot : slots) {
                if (slot.getDayOfWeek() != dow) {
                    continue;
                }
                LocalDateTime start = date.atTime(slot.getStartTime());
                if (onlyFuture && !start.isAfter(now)) {
                    continue;
                }
                GymClass c = slot.getGymClass();
                LocalDateTime end = start.plusMinutes(c.getDurationMinutes());
                sessions.add(new Session(slot.getId(), c.getId(), c.getName(), c.getCategoryName(),
                        c.getIntensity(), c.getLevel().getLabel(), slot.getCoach(), slot.getRoom(), start, end,
                        slot.getCapacity(), booked.getOrDefault(key(c.getId(), start), 0),
                        scheduleService.isSuspended(start, end), c.getFormat().name()));
            }
        }

        sessions.sort(Comparator.comparing(Session::startTime).thenComparing(Session::className));
        return sessions;
    }

    private static String key(Long classId, LocalDateTime start) {
        return classId + "@" + start;
    }

    // ----- Administración del horario -----

    @Transactional
    public ClassSlot saveSlot(Long id, Long classId, int dayOfWeek, LocalTime startTime, String coach,
                              String room, int capacity) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Día de la semana no válido");
        }
        if (capacity < 1 || capacity > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El aforo debe estar entre 1 y 200");
        }
        GymClass gymClass = classRepository.findById(classId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clase no encontrada"));
        if (capacity > gymClass.getFormat().getMaxCapacity()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "En «" + gymClass.getFormat().getLabel()
                    + "» caben como máximo " + gymClass.getFormat().getMaxCapacity() + " personas por sesión");
        }

        ClassSlot slot = id == null ? new ClassSlot() : slotRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hueco no encontrado"));
        slot.setGymClass(gymClass);
        slot.setDayOfWeek(dayOfWeek);
        slot.setStartTime(startTime.withSecond(0).withNano(0));
        slot.setCoach(coach.trim());
        slot.setRoom(room.trim());
        slot.setCapacity(capacity);
        slot.setActive(true);
        return slotRepository.save(slot);
    }

    /** Se desactiva en vez de borrarse: las reservas pasadas siguen apuntando a él. */
    @Transactional
    public void deleteSlot(Long id) {
        slotRepository.findById(id).ifPresent(slot -> {
            slot.setActive(false);
            slotRepository.save(slot);
        });
    }
}
