package com.pulso.group;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.booking.service.BookingManager;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.membership.MembershipPlan;
import com.pulso.schedule.ClassSlot;
import com.pulso.schedule.ClassSlotRepository;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** Grupos de entreno: reservan cada sesión del periodo a cada socio fijo y admiten invitados de un día. */
class TrainingGroupTests {

    private final TrainingGroupRepository groups = mock(TrainingGroupRepository.class);
    private final ClassSlotRepository slots = mock(ClassSlotRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final BookingManager manager = mock(BookingManager.class);
    private final TrainingGroupService service = new TrainingGroupService(groups, slots, users, bookings, manager);

    /** El lunes de dentro de dos semanas: todo el periodo es futuro. */
    private final LocalDate monday = LocalDate.now().plusWeeks(2).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    private final GymClass wod = new GymClass();
    private ClassSlot mon7;
    private ClassSlot wed7;
    private User ana;
    private User luis;

    @BeforeEach
    void setUp() {
        wod.setId(1L);
        wod.setName("WOD");
        wod.setDurationMinutes(60);
        mon7 = slot(10L, 1, 4);
        wed7 = slot(11L, 3, 4);
        ana = client(100L, "Ana", MembershipPlan.ILIMITADO);
        luis = client(101L, "Luis", null);
        when(slots.findAllById(any())).thenReturn(List.of(mon7, wed7));
        when(users.findAllById(any())).thenReturn(List.of(ana, luis));
        when(groups.save(any())).thenAnswer(inv -> {
            TrainingGroup g = inv.getArgument(0);
            if (g.getId() == null) ReflectionTestUtils.setField(g, "id", 7L);
            when(groups.findWithAllById(7L)).thenReturn(Optional.of(g));
            return g;
        });
        when(manager.createGroupBooking(any(), anyLong(), any(), any())).thenReturn(new Booking());
    }

    private ClassSlot slot(Long id, int day, int capacity) {
        ClassSlot s = new ClassSlot();
        ReflectionTestUtils.setField(s, "id", id);
        s.setGymClass(wod);
        s.setDayOfWeek(day);
        s.setStartTime(LocalTime.of(7, 0));
        s.setCoach("Iván");
        s.setRoom("Box");
        s.setCapacity(capacity);
        s.setActive(true);
        return s;
    }

    private static User client(Long id, String name, MembershipPlan plan) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setName(name);
        u.setRole(Role.CLIENT);
        u.setPlan(plan);
        return u;
    }

    @Test
    void unaSemanaConDosSesionesReservaCuatroPlazas() {
        var result = service.create("Madrugadores", List.of(10L, 11L), List.of(100L, 101L), monday, monday.plusDays(6));

        assertThat(result.created()).isEqualTo(4);
        assertThat(result.skipped()).isZero();
        verify(manager).createGroupBooking(any(), eq(100L), eq(mon7), eq(monday.atTime(7, 0)));
        verify(manager).createGroupBooking(any(), eq(101L), eq(wed7), eq(monday.plusDays(2).atTime(7, 0)));
        assertThat(result.group().members()).extracting(TrainingGroupService.MemberInfo::plan)
                .containsExactly("Ilimitado", "Por clase");
    }

    @Test
    void unMesSonCuatroSemanasDeSesiones() {
        var result = service.create("Madrugadores", List.of(10L, 11L), List.of(100L, 101L), monday, monday.plusDays(27));

        assertThat(result.created()).isEqualTo(4 * 2 * 2);
    }

    @Test
    void unaSesionLlenaSeSaltaYNoDeshaceLasDemas() {
        when(manager.createGroupBooking(any(), eq(101L), eq(wed7), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "No quedan plazas"));

        var result = service.create("Madrugadores", List.of(10L, 11L), List.of(100L, 101L), monday, monday.plusDays(6));

        assertThat(result.created()).isEqualTo(3);
        assertThat(result.skipped()).isEqualTo(1);
    }

    @Test
    void masSociosQuePlazasNoSeCrea() {
        when(slots.findAllById(any())).thenReturn(List.of(slot(10L, 1, 1)));

        assertThatThrownBy(() -> service.create("Grande", List.of(10L), List.of(100L, 101L), monday, monday.plusDays(6)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("solo tiene 1 plazas");
        verify(manager, never()).createGroupBooking(any(), anyLong(), any(), any());
    }

    @Test
    void invitadoDeUnDiaSoloEnUnaSesionDelGrupo() {
        when(users.findAllById(any())).thenReturn(List.of(ana));
        service.create("Madrugadores", List.of(10L, 11L), List.of(100L), monday, monday.plusDays(13));
        User marta = client(102L, "Marta", null);
        when(users.findAllById(any())).thenReturn(List.of(marta));

        assertThatThrownBy(() -> service.addGuest(7L, 102L, monday.plusDays(1).atTime(7, 0)))
                .hasMessageContaining("no es una sesión del grupo");

        LocalDateTime wednesday = monday.plusDays(2).atTime(7, 0);
        service.addGuest(7L, 102L, wednesday);
        verify(manager, times(1)).createGroupBooking(any(), eq(102L), eq(wed7), eq(wednesday));
    }
}
