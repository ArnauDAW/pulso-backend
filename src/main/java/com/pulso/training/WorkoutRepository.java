package com.pulso.training;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface WorkoutRepository extends JpaRepository<Workout, Long> {

    @EntityGraph(attributePaths = { "sets", "sets.exercise", "routine" })
    List<Workout> findByUser_IdOrderByStartedAtDesc(Long userId);

    @EntityGraph(attributePaths = { "sets", "sets.exercise", "routine" })
    List<Workout> findByUser_IdOrderByStartedAtDesc(Long userId, Pageable page);

    long countByUser_Id(Long userId);

    long countByStartedAtGreaterThanEqual(LocalDateTime from);

    /** Entrenos de todos los socios con sus series (para la parte colaborativa). */
    @EntityGraph(attributePaths = { "sets", "routine", "user" })
    @Query("SELECT w FROM Workout w WHERE w.startedAt >= :from")
    List<Workout> findAllSince(@org.springframework.data.repository.query.Param("from") LocalDateTime from);

    /** Series de entrenos hechos con rutinas copiadas de plantillas: [userId, templateId, workoutId, startedAt, exerciseId, peso, reps]. */
    @Query("""
            SELECT w.user.id, r.template.id, w.id, w.startedAt, s.exercise.id, s.weightKg, s.reps
            FROM WorkoutSet s JOIN s.workout w JOIN w.routine r
            WHERE r.template IS NOT NULL AND w.startedAt >= :from
            """)
    List<Object[]> templateSetsSince(@org.springframework.data.repository.query.Param("from") LocalDateTime from);
}
