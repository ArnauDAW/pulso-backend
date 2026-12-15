package com.pulso.schedule;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Horario del gimnasio.
 * - Público: horario de apertura, horario semanal de clases y sesiones con plazas libres.
 * - /api/admin/schedule/** (admin): apertura, días cerrados, horas suspendidas y huecos de clase.
 */
@RestController
public class ScheduleController {

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");

    private final ScheduleService schedule;
    private final TimetableService timetable;

    public ScheduleController(ScheduleService schedule, TimetableService timetable) {
        this.schedule = schedule;
        this.timetable = timetable;
    }

    // ----- DTO -----

    public record PeriodDto(LocalTime start, LocalTime end) {
    }

    /** cancelledBookings: reservas canceladas al suspender (solo al crearlo; 0 en los listados). */
    public record BlockedSlotDto(Long id, LocalDateTime startTime, LocalDateTime endTime, String reason,
                                 int cancelledBookings) {
        static BlockedSlotDto from(BlockedSlot b) {
            return new BlockedSlotDto(b.getId(), b.getStartTime(), b.getEndTime(), b.getReason(), 0);
        }
    }

    public record DayScheduleDto(
            LocalDate date,
            boolean closed,
            boolean holiday,
            String closedReason,
            List<PeriodDto> periods,
            List<BlockedSlotDto> blocked) {
    }

    public record DayHoursDto(
            @NotNull Integer dayOfWeek,
            LocalTime morningStart,
            LocalTime morningEnd,
            LocalTime afternoonStart,
            LocalTime afternoonEnd) {
        static DayHoursDto from(OpeningHours h) {
            return new DayHoursDto(h.getDayOfWeek(), h.getMorningStart(), h.getMorningEnd(),
                    h.getAfternoonStart(), h.getAfternoonEnd());
        }

        OpeningHours toEntity() {
            return new OpeningHours(dayOfWeek, morningStart, morningEnd, afternoonStart, afternoonEnd);
        }
    }

    public record ClosedPeriodDto(Long id, LocalDate startDate, LocalDate endDate, String reason,
                                  int cancelledBookings) {
        static ClosedPeriodDto from(ClosedPeriod c) {
            return new ClosedPeriodDto(c.getId(), c.getStartDate(), c.getEndDate(), c.getReason(), 0);
        }
    }

    public record ClosedPeriodRequest(
            @NotNull(message = "Indica el primer día") LocalDate startDate,
            LocalDate endDate,
            @Size(max = 120, message = "El motivo no puede superar los 120 caracteres") String reason) {
    }

    public record BlockedSlotRequest(
            @NotNull(message = "Indica la hora de inicio") LocalDateTime startTime,
            @NotNull(message = "Indica la hora de fin") LocalDateTime endTime,
            @Size(max = 120, message = "El motivo no puede superar los 120 caracteres") String reason) {
    }

    public record AdminScheduleDto(
            List<DayHoursDto> weeklyHours,
            List<ClosedPeriodDto> closures,
            List<BlockedSlotDto> blockedSlots) {
    }

    public record SlotDto(Long id, Long classId, String className, String category, int dayOfWeek,
                          LocalTime startTime, int durationMinutes, String coach, String room, int capacity,
                          String format) {
        static SlotDto from(ClassSlot s) {
            return new SlotDto(s.getId(), s.getGymClass().getId(), s.getGymClass().getName(),
                    s.getGymClass().getCategoryName(), s.getDayOfWeek(), s.getStartTime(),
                    s.getGymClass().getDurationMinutes(), s.getCoach(), s.getRoom(), s.getCapacity(),
                    s.getGymClass().getFormat().name());
        }
    }

    public record SlotRequest(
            @NotNull(message = "Elige la clase") Long classId,
            @NotNull(message = "Elige el día") Integer dayOfWeek,
            @NotNull(message = "Indica la hora") LocalTime startTime,
            @jakarta.validation.constraints.NotBlank(message = "Indica el monitor") @Size(max = 60) String coach,
            @jakarta.validation.constraints.NotBlank(message = "Indica la sala") @Size(max = 40) String room,
            @NotNull(message = "Indica el aforo") Integer capacity) {
    }

    public record SessionDto(Long slotId, Long classId, String className, String category, int intensity,
                             String level, String coach, String room, LocalDateTime startTime,
                             LocalDateTime endTime, int capacity, int booked, int free, boolean suspended,
                             String format) {
        static SessionDto from(TimetableService.Session s) {
            return new SessionDto(s.slotId(), s.classId(), s.className(), s.category(), s.intensity(), s.level(),
                    s.coach(), s.room(), s.startTime(), s.endTime(), s.capacity(), s.booked(), s.free(), s.suspended(),
                    s.format());
        }
    }

    // ----- Público -----

    /** Horario semanal de clases. */
    @GetMapping("/api/schedule/classes")
    public List<SlotDto> classes() {
        return timetable.weeklySlots().stream().map(SlotDto::from).toList();
    }

    /** Sesiones entre dos fechas con sus plazas libres (por defecto, los próximos 7 días). */
    @GetMapping("/api/schedule/sessions")
    public List<SessionDto> sessions(@RequestParam(required = false) LocalDate from,
                                     @RequestParam(required = false) LocalDate to) {
        LocalDate start = from == null ? LocalDate.now(ZONE) : from;
        LocalDate end = to == null ? start.plusDays(6) : to;
        return timetable.sessionsBetween(start, end, true).stream().map(SessionDto::from).toList();
    }

    @GetMapping("/api/schedule/day")
    public DayScheduleDto day(@RequestParam LocalDate date) {
        var closure = schedule.closureFor(date);
        return new DayScheduleDto(
                date,
                schedule.periodsFor(date).isEmpty(),
                closure.isPresent(),
                closure.map(ClosedPeriod::getReason).orElse(null),
                schedule.periodsFor(date).stream().map(p -> new PeriodDto(p.start(), p.end())).toList(),
                schedule.blockedSlotsFor(date).stream().map(BlockedSlotDto::from).toList());
    }

    /** Horario semanal (para mostrarlo en la web). */
    @GetMapping("/api/schedule/week")
    public List<DayHoursDto> week() {
        return schedule.weeklyHours().stream().map(DayHoursDto::from).toList();
    }

    // ----- Administración -----

    @GetMapping("/api/admin/schedule")
    public AdminScheduleDto adminSchedule() {
        LocalDate today = LocalDate.now(ZONE);
        return new AdminScheduleDto(
                week(),
                schedule.upcomingClosures(today).stream().map(ClosedPeriodDto::from).toList(),
                schedule.upcomingBlockedSlots(today.atStartOfDay()).stream().map(BlockedSlotDto::from).toList());
    }

    @PutMapping("/api/admin/schedule/hours")
    public List<DayHoursDto> updateHours(@Valid @RequestBody List<@Valid DayHoursDto> days) {
        return schedule.updateWeeklyHours(days.stream().map(DayHoursDto::toEntity).toList())
                .stream().map(DayHoursDto::from).toList();
    }

    @PostMapping("/api/admin/schedule/closures")
    @ResponseStatus(HttpStatus.CREATED)
    public ClosedPeriodDto addClosure(@Valid @RequestBody ClosedPeriodRequest request) {
        var added = schedule.addClosure(request.startDate(), request.endDate(), request.reason());
        ClosedPeriod c = added.value();
        return new ClosedPeriodDto(c.getId(), c.getStartDate(), c.getEndDate(), c.getReason(), added.cancelledBookings());
    }

    @DeleteMapping("/api/admin/schedule/closures/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteClosure(@PathVariable Long id) {
        schedule.deleteClosure(id);
    }

    @PostMapping("/api/admin/schedule/blocked")
    @ResponseStatus(HttpStatus.CREATED)
    public BlockedSlotDto addBlocked(@Valid @RequestBody BlockedSlotRequest request) {
        var added = schedule.addBlockedSlot(request.startTime(), request.endTime(), request.reason());
        BlockedSlot b = added.value();
        return new BlockedSlotDto(b.getId(), b.getStartTime(), b.getEndTime(), b.getReason(), added.cancelledBookings());
    }

    @DeleteMapping("/api/admin/schedule/blocked/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBlocked(@PathVariable Long id) {
        schedule.deleteBlockedSlot(id);
    }

    /** Ocupación media de cada sesión semanal en las últimas semanas (1–8, por defecto 4). */
    @GetMapping("/api/admin/schedule/occupancy")
    public List<TimetableService.SlotOccupancy> occupancy(@RequestParam(defaultValue = "4") int weeks) {
        return timetable.occupancy(Math.max(1, Math.min(weeks, 8)));
    }

    @PostMapping("/api/admin/schedule/slots")
    @ResponseStatus(HttpStatus.CREATED)
    public SlotDto addSlot(@Valid @RequestBody SlotRequest r) {
        return SlotDto.from(timetable.saveSlot(null, r.classId(), r.dayOfWeek(), r.startTime(), r.coach(), r.room(), r.capacity()));
    }

    @PutMapping("/api/admin/schedule/slots/{id}")
    public SlotDto updateSlot(@PathVariable Long id, @Valid @RequestBody SlotRequest r) {
        return SlotDto.from(timetable.saveSlot(id, r.classId(), r.dayOfWeek(), r.startTime(), r.coach(), r.room(), r.capacity()));
    }

    @DeleteMapping("/api/admin/schedule/slots/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSlot(@PathVariable Long id) {
        timetable.deleteSlot(id);
    }
}
