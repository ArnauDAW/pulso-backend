package com.pulso.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Clases particulares: solo se ofrecen horas con el gimnasio abierto y el monitor libre. */
class PrivateSessionTests {

    private final GymClassRepository classes = mock(GymClassRepository.class);
    private final ClassSlotRepository slots = mock(ClassSlotRepository.class);
    private final OpeningHoursRepository hours = mock(OpeningHoursRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final ScheduleService schedule = mock(ScheduleService.class);
    private final PrivateSessionService service = new PrivateSessionService(classes, slots, hours, bookings,
            schedule, mock(BookingManager.class));

    /** Un día dentro del plazo y lejos de «ahora», para que la antelación mínima no influya. */
    private final LocalDate day = LocalDate.now().plusDays(3);
    private final GymClass boxeo = gymClass(1L, "Boxeo", 60);
    private final GymClass fuerza = gymClass(2L, "Fuerza", 60);

    private static GymClass gymClass(Long id, String name, int minutes) {
        GymClass c = new GymClass();
        c.setId(id);
        c.setName(name);
        c.setDurationMinutes(minutes);
        c.setActive(true);
        return c;
    }

    private ClassSlot slot(GymClass gymClass, String time, String coach) {
        ClassSlot s = new ClassSlot();
        s.setGymClass(gymClass);
        s.setDayOfWeek(day.getDayOfWeek().getValue());
        s.setStartTime(LocalTime.parse(time));
        s.setCoach(coach);
        s.setCapacity(20);
        s.setActive(true);
        return s;
    }

    @BeforeEach
    void setUp() {
        when(classes.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(boxeo));
        // Abre solo por la mañana, de 9 a 12
        when(hours.findByDayOfWeek(anyInt())).thenReturn(Optional.of(
                new OpeningHours(day.getDayOfWeek().getValue(), LocalTime.of(9, 0), LocalTime.of(12, 0), null, null)));
        when(bookings.findPrivateOverlapping(any(), any(), any())).thenReturn(List.of());
    }

    private List<String> freeTimes() {
        return service.freeTimes(1L, day).stream().map(f -> f.time().toString()).toList();
    }

    @Test
    void offersEveryHalfHourInsideOpeningHours() {
        ClassSlot boxeoSlot = slot(boxeo, "19:00", "Iván");
        when(slots.findByGymClass_IdAndActiveTrue(anyLong())).thenReturn(List.of(boxeoSlot));
        when(slots.findByDayOfWeekAndActiveTrueOrderByStartTimeAsc(anyInt())).thenReturn(List.of(boxeoSlot));

        // 60 min dentro de 9:00–12:00: la última empieza a las 11:00
        assertThat(freeTimes()).containsExactly("09:00", "09:30", "10:00", "10:30", "11:00");
    }

    @Test
    void skipsTimesWhenTheCoachTeachesAnotherClass() {
        ClassSlot boxeoSlot = slot(boxeo, "19:00", "Iván");
        ClassSlot fuerzaSlot = slot(fuerza, "10:00", "Iván");
        when(slots.findByGymClass_IdAndActiveTrue(anyLong())).thenReturn(List.of(boxeoSlot));
        when(slots.findByDayOfWeekAndActiveTrueOrderByStartTimeAsc(anyInt())).thenReturn(List.of(boxeoSlot, fuerzaSlot));

        // Iván da Fuerza de 10:00 a 11:00: no puede empezar a las 9:30, 10:00 ni 10:30
        assertThat(freeTimes()).containsExactly("09:00", "11:00");
    }

    @Test
    void skipsTimesTakenByAnotherPrivateClass() {
        ClassSlot boxeoSlot = slot(boxeo, "19:00", "Iván");
        when(slots.findByGymClass_IdAndActiveTrue(anyLong())).thenReturn(List.of(boxeoSlot));
        when(slots.findByDayOfWeekAndActiveTrueOrderByStartTimeAsc(anyInt())).thenReturn(List.of(boxeoSlot));
        Booking other = new Booking();
        other.setCoach("Iván");
        other.setStartTime(day.atTime(9, 0));
        other.setEndTime(day.atTime(10, 0));
        when(bookings.findPrivateOverlapping(any(), any(), any())).thenReturn(List.of(other));

        assertThat(freeTimes()).containsExactly("10:00", "10:30", "11:00");
    }

    @Test
    void anotherCoachOfTheSameActivityCanTakeIt() {
        ClassSlot ivan = slot(boxeo, "10:00", "Iván");
        ClassSlot javi = slot(boxeo, "19:00", "Javi");
        when(slots.findByGymClass_IdAndActiveTrue(anyLong())).thenReturn(List.of(ivan, javi));
        when(slots.findByDayOfWeekAndActiveTrueOrderByStartTimeAsc(anyInt())).thenReturn(List.of(ivan, javi));

        var times = service.freeTimes(1L, day);
        assertThat(times).hasSize(5);
        assertThat(times.stream().filter(t -> t.time().equals(LocalTime.of(10, 0))).findFirst().orElseThrow().coach())
                .isEqualTo("Javi");
    }

    @Test
    void nothingOnSuspendedHours() {
        ClassSlot boxeoSlot = slot(boxeo, "19:00", "Iván");
        when(slots.findByGymClass_IdAndActiveTrue(anyLong())).thenReturn(List.of(boxeoSlot));
        when(slots.findByDayOfWeekAndActiveTrueOrderByStartTimeAsc(anyInt())).thenReturn(List.of(boxeoSlot));
        when(schedule.isSuspended(any(), any())).thenReturn(true);

        assertThat(freeTimes()).isEmpty();
    }
}
