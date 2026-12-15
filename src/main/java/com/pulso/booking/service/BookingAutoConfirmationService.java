package com.pulso.booking.service;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;

import java.time.Clock;

import java.time.LocalDateTime;

import java.time.ZoneId;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marca como COMPLETADAS las reservas confirmadas que el administrador no haya
 * cerrado cuando termina el día de la reserva: a las 00:00 (hora peninsular
 * española) del día siguiente. Así en el panel solo quedan por cerrar las
 * reservas del día en curso.
 *
 * Hasta ese momento el administrador puede marcarla como completada, como
 * no presentada o cancelarla; después cuenta como clase realizada y entra
 * en las estadísticas del negocio.
 */
@Service
public class BookingAutoConfirmationService {

    private static final Logger log = LoggerFactory.getLogger(BookingAutoConfirmationService.class);

    static final ZoneId ZONE = ZoneId.of("Europe/Madrid");

    private static final List<BookingStatus> ACTIVE_STATUSES = List.of(BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final ActivityEventService activityEventService;
    private final Clock clock;

    @Autowired
    public BookingAutoConfirmationService(
            BookingRepository bookingRepository,
            ActivityEventService activityEventService) {
        this(bookingRepository, activityEventService, Clock.system(ZONE));
    }

    BookingAutoConfirmationService(
            BookingRepository bookingRepository,
            ActivityEventService activityEventService,
            Clock clock) {
        this.bookingRepository = bookingRepository;
        this.activityEventService = activityEventService;
        this.clock = clock;
    }

    /**
     * Se ejecuta cada día a las 00:00, hora peninsular española.
     */
    @Scheduled(cron = "0 0 0 * * *", zone = "Europe/Madrid")
    @Transactional
    public void completePastBookings() {
        completeBookingsBefore(completionCutoff(LocalDateTime.now(clock)));
    }

    /**
     * Recupera también las reservas atrasadas si el backend se reinició
     * o estuvo apagado a medianoche.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void recoverPastBookingsOnStartup() {
        completeBookingsBefore(completionCutoff(LocalDateTime.now(clock)));
    }

    /**
     * Devuelve el inicio del día de hoy: se completan las reservas de ayer y
     * anteriores; las de hoy siguen abiertas hasta medianoche.
     */
    static LocalDateTime completionCutoff(LocalDateTime now) {
        return now.toLocalDate().atStartOfDay();
    }

    int completeBookingsBefore(LocalDateTime cutoff) {
        List<Booking> bookings = bookingRepository.findUncompletedBookingsBefore(
                cutoff,
                ACTIVE_STATUSES);

        int completedCount = 0;

        for (Booking booking : bookings) {
            // Comprobación defensiva por si el estado cambió durante el proceso.
            if (!ACTIVE_STATUSES.contains(booking.getStatus())) {
                continue;
            }

            booking.setStatus(BookingStatus.COMPLETED);
            bookingRepository.save(booking);

            activityEventService.record(
                    "BOOKING_AUTO_COMPLETED",
                    "La reserva #" + booking.getId()
                            + " (" + booking.getClient().getName() + ")"
                            + " se ha marcado como completada automáticamente"
                            + " al terminar el día de la reserva",
                    booking,
                    null);

            completedCount++;
        }

        if (completedCount > 0) {
            log.info(
                    "{} reservas marcadas como asistidas (hasta {})",
                    completedCount,
                    cutoff);
        }

        return completedCount;
    }
}
