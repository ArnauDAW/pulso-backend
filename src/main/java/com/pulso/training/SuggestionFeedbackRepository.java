package com.pulso.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface SuggestionFeedbackRepository extends JpaRepository<SuggestionFeedback, Long> {

    List<SuggestionFeedback> findByUser_IdAndCreatedAtGreaterThanEqual(Long userId, LocalDateTime from);

    /** Filas [kind, action, total] desde una fecha (métricas del admin). */
    @Query("""
            SELECT f.kind, f.action, COUNT(f) FROM SuggestionFeedback f
            WHERE f.createdAt >= :from GROUP BY f.kind, f.action
            """)
    List<Object[]> countByKindAndAction(@org.springframework.data.repository.query.Param("from") LocalDateTime from);
}
