package com.pulso.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.gymclass.repository.GymClassRepository;
import com.pulso.membership.MembershipService;
import com.pulso.schedule.ClassSlotRepository;
import com.pulso.schedule.ScheduleService;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Cancelar con menos de 2 horas de antelación gasta la clase del plan. */
class LateCancellationTests {

    private final BookingRepository repository = mock(BookingRepository.class);
    private final BookingManager manager = new BookingManager(repository,
            mock(UserRepository.class), mock(GymClassRepository.class), mock(ClassSlotRepository.class),
            mock(ScheduleService.class), mock(MembershipService.class));

    private Booking booking(LocalDateTime start) {
        User client = new User();
        ReflectionTestUtils.setField(client, "id", 7L);
        Booking booking = new Booking();
        booking.setClient(client);
        booking.setStartTime(start);
        booking.setStatus(BookingStatus.CONFIRMED);
        when(repository.findWithDetailsById(1L)).thenReturn(Optional.of(booking));
        when(repository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        return booking;
    }

    @Test
    void cancellingWithTimeIsFree() {
        booking(LocalDateTime.now().plusHours(5));
        Booking result = manager.cancelBooking(1L, 7L, false);
        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(result.isLateCancellation()).isFalse();
    }

    @Test
    void cancellingLessThanTwoHoursBeforeIsLate() {
        booking(LocalDateTime.now().plusMinutes(90));
        Booking result = manager.cancelBooking(1L, 7L, false);
        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(result.isLateCancellation()).isTrue();
    }

    @Test
    void receptionCancellationIsNeverLate() {
        booking(LocalDateTime.now().plusMinutes(30));
        Booking result = manager.cancelBooking(1L, 1L, true);
        assertThat(result.isLateCancellation()).isFalse();
    }
}
