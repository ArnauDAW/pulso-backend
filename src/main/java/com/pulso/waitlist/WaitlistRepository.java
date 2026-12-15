package com.pulso.waitlist;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface WaitlistRepository extends JpaRepository<WaitlistEntry, Long> {

    /** La cola de una sesión, por orden de llegada (con el socio y la clase ya cargados). */
    @Query("""
            select w from WaitlistEntry w join fetch w.client join fetch w.gymClass
            where w.gymClass.id = :classId and w.startTime = :startTime
            order by w.createdAt asc, w.id asc
            """)
    List<WaitlistEntry> findQueue(@Param("classId") Long classId, @Param("startTime") LocalDateTime startTime);

    /** Las esperas de un socio en sesiones que aún no han empezado. */
    @Query("""
            select w from WaitlistEntry w join fetch w.gymClass
            where w.client.id = :clientId and w.startTime > :now
            order by w.startTime asc
            """)
    List<WaitlistEntry> findUpcomingByClient(@Param("clientId") Long clientId, @Param("now") LocalDateTime now);

    /** Todas las esperas de sesiones futuras (panel del administrador). */
    @Query("""
            select w from WaitlistEntry w join fetch w.client join fetch w.gymClass
            where w.startTime > :now
            order by w.startTime asc, w.createdAt asc, w.id asc
            """)
    List<WaitlistEntry> findUpcoming(@Param("now") LocalDateTime now);

    /** Cuántos llegaron antes que esta entrada a la misma sesión. */
    @Query("""
            select count(w) from WaitlistEntry w
            where w.gymClass.id = :classId and w.startTime = :startTime
              and (w.createdAt < :createdAt or (w.createdAt = :createdAt and w.id < :id))
            """)
    long countAhead(@Param("classId") Long classId, @Param("startTime") LocalDateTime startTime,
                    @Param("createdAt") LocalDateTime createdAt, @Param("id") Long id);

    Optional<WaitlistEntry> findByClient_IdAndGymClass_IdAndStartTime(Long clientId, Long classId, LocalDateTime startTime);

    boolean existsByClient_IdAndGymClass_IdAndStartTime(Long clientId, Long classId, LocalDateTime startTime);

    /** Al suspender horas o cerrar días, las esperas de esas sesiones ya no sirven. */
    @Modifying
    @Transactional
    @Query("delete from WaitlistEntry w where w.startTime >= :from and w.startTime < :to")
    int deleteBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
