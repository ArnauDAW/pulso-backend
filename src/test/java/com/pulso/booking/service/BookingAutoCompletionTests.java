package com.pulso.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.user.entity.User;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

class BookingAutoCompletionTests {

    @Test
    void justAfterMidnightYesterdaysBookingsAreCompleted() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 4, 0, 0);

        // Una reserva del martes 3 a las 17:00 se completa al empezar el miércoles 4.
        assertThat(BookingAutoConfirmationService.completionCutoff(now))
                .isEqualTo(LocalDateTime.of(2026, 11, 4, 0, 0));
        assertThat(LocalDateTime.of(2026, 11, 3, 17, 0))
                .isBefore(BookingAutoConfirmationService.completionCutoff(now));
    }

    @Test
    void todaysBookingsStayOpenUntilTheEndOfTheDay() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 3, 23, 59);

        // A las 23:59 del martes la reserva de las 17:00 sigue abierta para el admin.
        assertThat(LocalDateTime.of(2026, 11, 3, 17, 0))
                .isAfterOrEqualTo(BookingAutoConfirmationService.completionCutoff(now));
    }

    @Test
    void scheduledRunCompletesConfirmedButNotUnpaidBookings() {
        BookingRepository repository = mock(BookingRepository.class);
        ActivityEventService activity = mock(ActivityEventService.class);

        ZoneId zone = ZoneId.of("Europe/Madrid");
        Clock clock = Clock.fixed(
                ZonedDateTime.of(2026, 10, 30, 0, 0, 0, 0, zone).toInstant(),
                zone);

        User client = new User();
        client.setName("Socio");

        Booking cancelled = new Booking();
        cancelled.setClient(client);
        cancelled.setStatus(BookingStatus.CANCELLED);

        Booking confirmed = new Booking();
        confirmed.setClient(client);
        confirmed.setStatus(BookingStatus.CONFIRMED);

        when(repository.findUncompletedBookingsBefore(
                eq(LocalDateTime.of(2026, 10, 30, 0, 0)),
                anyList()))
                .thenReturn(List.of(cancelled, confirmed));

        new BookingAutoConfirmationService(repository, activity, clock)
                .completePastBookings();

        // Cancelada mientras se procesaba: no se completa
        assertThat(cancelled.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(confirmed.getStatus()).isEqualTo(BookingStatus.COMPLETED);
        verify(activity, org.mockito.Mockito.times(1))
                .record(eq("BOOKING_AUTO_COMPLETED"), any(), any(), eq(null));
    }
}
