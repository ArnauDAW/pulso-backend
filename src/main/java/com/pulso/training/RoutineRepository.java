package com.pulso.training;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface RoutineRepository extends JpaRepository<Routine, Long> {

    @EntityGraph(attributePaths = { "exercises", "exercises.exercise", "template" })
    List<Routine> findByUser_IdOrderByActiveDescUpdatedAtDesc(Long userId);

    @EntityGraph(attributePaths = { "exercises", "exercises.exercise" })
    List<Routine> findByUserIsNullOrderByNameAsc();

    @EntityGraph(attributePaths = { "exercises", "exercises.exercise", "template", "user" })
    @Query("SELECT r FROM Routine r WHERE r.id = :id")
    Optional<Routine> findWithExercisesById(@org.springframework.data.repository.query.Param("id") Long id);

    /** Rutinas de socios con su plantilla de origen (para la parte colaborativa). */
    @EntityGraph(attributePaths = { "user", "template" })
    List<Routine> findByUserIsNotNullAndTemplateIsNotNull();

    long countByUserIsNotNull();

    long countByUserIsNotNullAndTemplateIsNotNull();
}
