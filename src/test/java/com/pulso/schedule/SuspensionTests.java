package com.pulso.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.user.entity.User;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Suspender clases cancela las reservas afectadas sin gastar clase del plan. */
class SuspensionTests {

    private final BlockedSlotRepository blocked = mock(BlockedSlotRepository.class);
    private final ClosedPeriodRepository closed = mock(ClosedPeriodRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final ScheduleService service = new ScheduleService(mock(OpeningHoursRepository.class), closed,
            blocked, bookings, mock(ActivityEventService.class), mock(com.pulso.waitlist.WaitlistRepository.class));

    private Booking booking() {
        User client = new User();
        client.setName("Laura");
        GymClass gymClass = new GymClass();
        gymClass.setName("Yoga");
        Booking booking = new Booking();
        booking.setClient(client);
        booking.setGymClass(gymClass);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setLateCancellation(true);
        return booking;
    }

    @Test
    void suspendingHoursCancelsBookingsWithoutCountingThem() {
        Booking affected = booking();
        LocalDateTime start = LocalDate.now().plusDays(3).atTime(18, 0);
        when(blocked.save(any(BlockedSlot.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookings.findByStatusAndStartTimeLessThanAndEndTimeGreaterThanAndStartTimeGreaterThan(
                eq(BookingStatus.CONFIRMED), eq(start.plusHours(2)), eq(start), any()))
                .thenReturn(List.of(affected));

        ScheduleService.Suspension<BlockedSlot> result = service.addBlockedSlot(start, start.plusHours(2), "Avería");

        assertThat(result.cancelledBookings()).isEqualTo(1);
        assertThat(affected.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(affected.isCancelledByGym()).isTrue();
        assertThat(affected.isLateCancellation()).isFalse();
    }

    @Test
    void closingDaysCoversTheWholeLastDay() {
        LocalDate day = LocalDate.now().plusDays(5);
        when(closed.save(any(ClosedPeriod.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookings.findByStatusAndStartTimeLessThanAndEndTimeGreaterThanAndStartTimeGreaterThan(
                eq(BookingStatus.CONFIRMED), eq(day.plusDays(2).atStartOfDay()), eq(day.atStartOfDay()), any()))
                .thenReturn(List.of(booking(), booking()));

        assertThat(service.addClosure(day, day.plusDays(1), null).cancelledBookings()).isEqualTo(2);
    }
}
