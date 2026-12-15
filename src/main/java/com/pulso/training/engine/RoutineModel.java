package com.pulso.training.engine;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Experience;
import com.pulso.fitness.Level;
import com.pulso.fitness.Sex;
import com.pulso.training.Equipment;
import com.pulso.training.Mechanics;
import com.pulso.training.MuscleGroup;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Datos de entrada y salida del recomendador de rutinas. Son objetos simples, sin JPA,
 * para que el algoritmo se pueda probar sin base de datos.
 */
public final class RoutineModel {

    private RoutineModel() {
    }

    // ===================== Entrada =====================

    public record ExerciseInfo(long id, String name, MuscleGroup muscle, Set<MuscleGroup> secondary,
                               Equipment equipment, Mechanics mechanics, Level level, Impact impact,
                               Set<BodyZone> zones) {
        public boolean usesWeight() {
            return equipment != Equipment.PESO_CORPORAL && equipment != Equipment.CARDIO;
        }
    }

    /**
     * Perfil del socio. Altura, peso, edad, sexo, experiencia y minutos por sesión pueden faltar
     * (los perfiles anteriores a la encuesta inicial no los tienen).
     */
    public record Profile(Goal goal, Level level, int availableDays, Set<BodyZone> injuries,
                          Double heightCm, Double weightKg, Integer age, Sex sex, Experience experience,
                          Integer sessionMinutes) {

        public Profile(Goal goal, Level level, int availableDays, Set<BodyZone> injuries, Double heightCm,
                       Double weightKg) {
            this(goal, level, availableDays, injuries, heightCm, weightKg, null, null, null, null);
        }

        /** Índice de masa corporal, o null si falta altura o peso. */
        public Double bmi() {
            if (heightCm == null || weightKg == null || heightCm <= 0) return null;
            double m = heightCm / 100.0;
            return weightKg / (m * m);
        }
    }

    public record PlannedExercise(long routineExerciseId, ExerciseInfo exercise, int sets, int repsMin,
                                  int repsMax, Double targetWeight) {
    }

    /** Rutina (del socio o plantilla del gimnasio). */
    public record RoutineInfo(long id, String name, Goal goal, Level level, int daysPerWeek, Long templateId,
                              List<PlannedExercise> exercises) {
    }

    public record SetLog(double weight, int reps) {
        /** 1RM estimado (Epley). */
        public double oneRepMax() {
            return reps <= 0 ? 0 : (reps == 1 ? weight : weight * (1 + reps / 30.0));
        }
    }

    /** Un entreno: series hechas por ejercicio. */
    public record Session(LocalDateTime date, Long routineId, Map<Long, List<SetLog>> setsByExercise) {
    }

    /** Resultado de un socio con una plantilla que copió (parte colaborativa). */
    public record Outcome(int workouts, double workoutsPerWeek, double progression) {
    }

    /** Otro socio: perfil, plantillas que usa y cómo le fue con cada una. */
    public record OtherMember(long userId, Profile profile, Map<Long, Outcome> outcomes) {
    }

    public record Settings(double alphaBase, int coldStartWorkouts, int neighbors, int minWorkouts,
                           int maxPerGoal) {
    }

    // ===================== Salida =====================

    public enum Kind {
        SUBIR_PESO("Subir peso"),
        BAJAR_PESO("Bajar peso"),
        CAMBIAR_EJERCICIO("Cambiar ejercicio"),
        ANADIR_EJERCICIO("Añadir ejercicio"),
        AJUSTAR_REPETICIONES("Ajustar repeticiones");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    /** Cambio concreto que se aplicaría a la rutina. */
    public record Change(Double newWeight, Long newExerciseId, String newExerciseName, Integer repsMin,
                         Integer repsMax, Integer sets) {
    }

    public record Adjustment(String key, Kind kind, long routineId, String routineName, Long routineExerciseId,
                             Long exerciseId, String exerciseName, String title, List<String> reasons,
                             Change change, int priority) {
    }

    public record RoutineSuggestion(long templateId, String name, Goal goal, Level level, int daysPerWeek,
                                    double score, double contentScore, Double collaborativeScore,
                                    int neighborsUsed, List<String> reasons, List<String> warnings,
                                    List<MuscleGroup.Region> newRegions, ClientProfiler.AdaptedRoutine adapted) {
    }

    public record Result(double alpha, int workouts, boolean coldStart, Double bmi, String bmiLabel,
                         boolean profileComplete, int neighborsFound, List<Adjustment> adjustments,
                         List<RoutineSuggestion> routines, ClientProfiler.Prescription prescription) {
    }
}
