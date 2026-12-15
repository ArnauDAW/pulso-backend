package com.pulso.booking.repository;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    /** Plazas ocupadas de una sesión (clase + fecha y hora). */
    @Query("""
            SELECT COUNT(a) FROM Booking a
            WHERE a.gymClass.id = :classId AND a.startTime = :startTime AND a.status IN :statuses
            """)
    long countBooked(@Param("classId") Long classId,
                     @Param("startTime") LocalDateTime startTime,
                     @Param("statuses") List<BookingStatus> statuses);

    /** Plazas ocupadas de todas las sesiones de un intervalo: filas [classId, startTime, total]. */
    @Query("""
            SELECT a.gymClass.id, a.startTime, COUNT(a) FROM Booking a
            WHERE a.startTime >= :from AND a.startTime < :to AND a.status IN :statuses
            GROUP BY a.gymClass.id, a.startTime
            """)
    List<Object[]> countBookedBetween(@Param("from") LocalDateTime from,
                                      @Param("to") LocalDateTime to,
                                      @Param("statuses") List<BookingStatus> statuses);

    /** El socio ya tiene otra reserva activa que se solapa con ese horario. */
    @Query("""
            SELECT COUNT(a) > 0 FROM Booking a
            WHERE a.client.id = :clientId AND a.status IN :statuses
              AND a.startTime < :endTime AND a.endTime > :startTime
              AND (:excludeId IS NULL OR a.id <> :excludeId)
            """)
    boolean clientHasOverlap(@Param("clientId") Long clientId,
                             @Param("startTime") LocalDateTime startTime,
                             @Param("endTime") LocalDateTime endTime,
                             @Param("statuses") List<BookingStatus> statuses,
                             @Param("excludeId") Long excludeId);

    /** Número de reservas en un estado por socio: filas [clientId, total]. */
    @Query("SELECT a.client.id, COUNT(a) FROM Booking a WHERE a.status = :status GROUP BY a.client.id")
    List<Object[]> countByStatusPerClient(@Param("status") BookingStatus status);

    long countByClient_IdAndStatus(Long clientId, BookingStatus status);

    /** Clases que gasta cada socio en un intervalo (con las cancelaciones tardías): filas [clientId, total]. */
    @Query("""
            SELECT a.client.id, COUNT(a) FROM Booking a
            WHERE a.startTime >= :from AND a.startTime < :to
              AND (a.status IN :statuses OR a.lateCancellation = true)
            GROUP BY a.client.id
            """)
    List<Object[]> countClassesPerClientBetween(@Param("from") LocalDateTime from,
                                                @Param("to") LocalDateTime to,
                                                @Param("statuses") List<BookingStatus> statuses);

    /** Clases que gasta un socio en un intervalo, con las cancelaciones tardías (límite de su plan). */
    @Query("""
            SELECT COUNT(a) FROM Booking a
            WHERE a.client.id = :clientId AND a.startTime >= :from AND a.startTime < :to
              AND (a.status IN :statuses OR a.lateCancellation = true)
            """)
    long countClientClassesBetween(@Param("clientId") Long clientId,
                                   @Param("from") LocalDateTime from,
                                   @Param("to") LocalDateTime to,
                                   @Param("statuses") List<BookingStatus> statuses);

    /** Reservas activas que se solapan con [from, to) y aún no han empezado (para suspender sesiones). */
    @EntityGraph(attributePaths = { "client", "gymClass", "group" })
    List<Booking> findByStatusAndStartTimeLessThanAndEndTimeGreaterThanAndStartTimeGreaterThan(
            BookingStatus status, LocalDateTime to, LocalDateTime from, LocalDateTime now);

    @EntityGraph(attributePaths = { "client", "gymClass", "slot", "group" })
    List<Booking> findByStartTimeGreaterThanEqualAndStartTimeLessThan(LocalDateTime from, LocalDateTime to);

    /** Fecha de la última clase completada de cada socio: filas [clientId, inicio]. */
    @Query("""
            SELECT a.client.id, MAX(a.startTime) FROM Booking a
            WHERE a.status = com.pulso.booking.entity.BookingStatus.COMPLETED
            GROUP BY a.client.id
            """)
    List<Object[]> findLastCompletedPerClient();

    @Query("SELECT DISTINCT a.client.id FROM Booking a WHERE a.status IN :statuses AND a.startTime > :now")
    List<Long> findClientIdsWithUpcoming(@Param("now") LocalDateTime now,
                                         @Param("statuses") List<BookingStatus> statuses);

    @EntityGraph(attributePaths = { "client", "gymClass", "slot", "group" })
    List<Booking> findByClient_IdOrderByStartTimeDesc(Long clientId);

    @EntityGraph(attributePaths = { "client", "gymClass", "slot", "group" })
    List<Booking> findAllByOrderByStartTimeAsc();

    @EntityGraph(attributePaths = { "client", "gymClass", "slot", "group" })
    @Query("""
            SELECT a FROM Booking a
            WHERE a.status IN :statuses AND a.startTime < :cutoff
            ORDER BY a.startTime ASC
            """)
    List<Booking> findUncompletedBookingsBefore(@Param("cutoff") LocalDateTime cutoff,
                                                        @Param("statuses") List<BookingStatus> statuses);

    @EntityGraph(attributePaths = { "client", "gymClass", "slot", "group" })
    Optional<Booking> findWithDetailsById(Long id);

    /** Reservas activas futuras de un socio (para marcar las sesiones ya reservadas). */
    @Query("""
            SELECT a FROM Booking a
            WHERE a.client.id = :clientId AND a.startTime > :now AND a.status IN :statuses
            """)
    List<Booking> findUpcomingByClient(@Param("clientId") Long clientId,
                                           @Param("now") LocalDateTime now,
                                           @Param("statuses") List<BookingStatus> statuses);

    /** Clases particulares activas que se solapan con [from, to). */
    @Query("""
            SELECT a FROM Booking a
            WHERE a.privateSession = true AND a.status IN :statuses
              AND a.startTime < :to AND a.endTime > :from
            """)
    List<Booking> findPrivateOverlapping(@Param("from") LocalDateTime from,
                                         @Param("to") LocalDateTime to,
                                         @Param("statuses") List<BookingStatus> statuses);

    /** Reservas de grupos de entreno desde una fecha (para el resumen de cada grupo). */
    @EntityGraph(attributePaths = { "client", "group" })
    List<Booking> findByGroupIsNotNullAndStartTimeAfter(LocalDateTime after);

    /** Reservas futuras de un grupo, de todos o de un socio. */
    List<Booking> findByGroup_IdAndStatusAndStartTimeAfter(Long groupId, BookingStatus status, LocalDateTime after);

    List<Booking> findByGroup_IdAndClient_IdAndStatusAndStartTimeAfter(Long groupId, Long clientId,
                                                                      BookingStatus status, LocalDateTime after);
}
