package com.pulso.waitlist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.booking.service.BookingManager;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.gymclass.repository.GymClassRepository;
import com.pulso.membership.MembershipService;
import com.pulso.schedule.ClassSlot;
import com.pulso.schedule.ScheduleService;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** Lista de espera: solo en sesiones completas y la plaza libre pasa al primero que pueda. */
class WaitlistTests {

    private final WaitlistRepository waitlist = mock(WaitlistRepository.class);
    private final BookingManager manager = mock(BookingManager.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final GymClassRepository classes = mock(GymClassRepository.class);
    private final ScheduleService schedule = mock(ScheduleService.class);
    private final MembershipService memberships = mock(MembershipService.class);
    private final ActivityEventService activity = mock(ActivityEventService.class);
    private final WaitlistService service =
            new WaitlistService(waitlist, manager, bookings, classes, schedule, memberships, activity);

    private final GymClass hiit = new GymClass();
    private final LocalDateTime tomorrow = LocalDateTime.now().plusDays(1).withHour(7).withMinute(30).withSecond(0).withNano(0);
    private User ana;
    private User luis;

    @BeforeEach
    void setUp() {
        hiit.setId(1L);
        hiit.setName("HIIT");
        hiit.setDurationMinutes(45);
        ana = client(100L, "Ana");
        luis = client(101L, "Luis");
        ClassSlot slot = new ClassSlot();
        slot.setGymClass(hiit);
        slot.setCapacity(6);
        when(classes.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(hiit));
        when(manager.slotFor(eq(1L), any())).thenReturn(slot);
        when(waitlist.save(any())).thenAnswer(inv -> {
            WaitlistEntry e = inv.getArgument(0);
            ReflectionTestUtils.setField(e, "id", 9L);
            return e;
        });
    }

    private static User client(Long id, String name) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setName(name);
        u.setRole(Role.CLIENT);
        return u;
    }

    private WaitlistEntry entry(Long id, User client) {
        WaitlistEntry e = new WaitlistEntry();
        ReflectionTestUtils.setField(e, "id", id);
        e.setClient(client);
        e.setGymClass(hiit);
        e.setStartTime(tomorrow);
        return e;
    }

    @Test
    void conLaSesionCompletaElSocioEntraEnLaListaConSuPuesto() {
        when(bookings.countBooked(eq(1L), eq(tomorrow), any())).thenReturn(6L);
        when(waitlist.countAhead(eq(1L), eq(tomorrow), any(), eq(9L))).thenReturn(2L);

        var result = service.join(ana, 1L, tomorrow);

        assertThat(result.position()).isEqualTo(3);
        verify(memberships).checkCanBook(ana, tomorrow);
    }

    @Test
    void siQuedanPlazasNoHayListaDeEspera() {
        when(bookings.countBooked(eq(1L), eq(tomorrow), any())).thenReturn(5L);

        assertThatThrownBy(() -> service.join(ana, 1L, tomorrow))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Aún quedan plazas");
        verify(waitlist, never()).save(any());
    }

    @Test
    void conMenosDeDosHorasNoSeApuntaNadie() {
        LocalDateTime soon = LocalDateTime.now().plusMinutes(90).withSecond(0).withNano(0);

        assertThatThrownBy(() -> service.join(ana, 1L, soon))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("menos de 2 horas");
    }

    @Test
    void laPlazaLibrePasaAlPrimeroDeLaCola() {
        Booking booking = new Booking();
        when(waitlist.findQueue(1L, tomorrow)).thenReturn(List.of(entry(1L, ana), entry(2L, luis)));
        when(manager.createBooking(100L, 1L, tomorrow, null)).thenReturn(booking);

        assertThat(service.promoteNext(1L, tomorrow)).contains(booking);
        verify(waitlist).deleteById(1L);
        verify(manager, never()).createBooking(eq(101L), anyLong(), any(), any());
        verify(activity).record(eq("WAITLIST_PROMOTED"), any(), eq(booking), eq(ana));
    }

    @Test
    void quienNoPuedeReservarSaleDeLaListaYPasaElSiguiente() {
        Booking booking = new Booking();
        when(waitlist.findQueue(1L, tomorrow)).thenReturn(List.of(entry(1L, ana), entry(2L, luis)));
        when(manager.createBooking(100L, 1L, tomorrow, null))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes otra clase reservada a esa hora"));
        when(manager.createBooking(101L, 1L, tomorrow, null)).thenReturn(booking);

        assertThat(service.promoteNext(1L, tomorrow)).contains(booking);
        verify(waitlist).deleteById(1L);
        verify(waitlist).deleteById(2L);
        verify(activity).record(eq("WAITLIST_SKIPPED"), any(), isNull(), eq(ana));
    }

    @Test
    void conMenosDeDosHorasLaPlazaQuedaLibreParaCualquiera() {
        LocalDateTime soon = LocalDateTime.now().plusMinutes(90).withSecond(0).withNano(0);

        assertThat(service.promoteNext(1L, soon)).isEmpty();
        verifyNoInteractions(waitlist);
    }
}
