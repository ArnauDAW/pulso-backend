package com.pulso.training;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Level;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Objetos que intercambian la web y la API de entrenamiento. */
public final class TrainingDtos {

    private TrainingDtos() {
    }

    public record ExerciseDto(Long id, String name, MuscleGroup muscleGroup, String muscleLabel, String region,
                              Set<MuscleGroup> secondaryMuscles, Equipment equipment, String equipmentLabel,
                              Mechanics mechanics, Level level, String levelLabel, String impact,
                              Set<BodyZone> stressedZones, boolean usesWeight, String description) {
        static ExerciseDto from(Exercise e) {
            return new ExerciseDto(e.getId(), e.getName(), e.getMuscleGroup(), e.getMuscleGroup().getLabel(),
                    e.getMuscleGroup().getRegion().name(), e.getSecondaryMuscles(), e.getEquipment(),
                    e.getEquipment().getLabel(), e.getMechanics(), e.getLevel(), e.getLevel().getLabel(),
                    e.getImpact().name(), e.getStressedZones(), weighted(e), e.getDescription());
        }
    }

    static boolean weighted(Exercise e) {
        return e.getEquipment() != Equipment.PESO_CORPORAL && e.getEquipment() != Equipment.CARDIO;
    }

    public record RoutineExerciseDto(Long id, Long exerciseId, String exerciseName, MuscleGroup muscleGroup,
                                     String muscleLabel, String equipmentLabel, boolean usesWeight, int position,
                                     int sets, int repsMin, int repsMax, int restSeconds, BigDecimal targetWeightKg) {
        static RoutineExerciseDto from(RoutineExercise r) {
            Exercise e = r.getExercise();
            return new RoutineExerciseDto(r.getId(), e.getId(), e.getName(), e.getMuscleGroup(),
                    e.getMuscleGroup().getLabel(), e.getEquipment().getLabel(), weighted(e), r.getPosition(),
                    r.getSets(), r.getRepsMin(), r.getRepsMax(), r.getRestSeconds(), r.getTargetWeightKg());
        }
    }

    public record RoutineDto(Long id, String name, String description, Goal goal, String goalLabel, Level level,
                             String levelLabel, int daysPerWeek, boolean template, Long templateId,
                             String templateName, boolean active, List<RoutineExerciseDto> exercises, int totalSets,
                             List<String> muscles, long workouts, LocalDateTime lastWorkoutAt, long members,
                             LocalDateTime updatedAt) {

        static RoutineDto from(Routine r, long workouts, LocalDateTime lastWorkoutAt, long members) {
            List<RoutineExerciseDto> items = r.getExercises().stream().map(RoutineExerciseDto::from).toList();
            List<String> muscles = r.getExercises().stream()
                    .map(x -> x.getExercise().getMuscleGroup())
                    .distinct()
                    .map(MuscleGroup::getLabel)
                    .toList();
            return new RoutineDto(r.getId(), r.getName(), r.getDescription(), r.getGoal(), r.getGoal().getLabel(),
                    r.getLevel(), r.getLevel().getLabel(), r.getDaysPerWeek(), r.isTemplate(),
                    r.getTemplate() == null ? null : r.getTemplate().getId(),
                    r.getTemplate() == null ? null : r.getTemplate().getName(), r.isActive(), items,
                    items.stream().mapToInt(RoutineExerciseDto::sets).sum(), muscles, workouts, lastWorkoutAt,
                    members, r.getUpdatedAt());
        }
    }

    public record RoutineExerciseRequest(
            @NotNull(message = "Falta el ejercicio") Long exerciseId,
            @NotNull @Min(value = 1, message = "Mínimo 1 serie") @Max(value = 10, message = "Máximo 10 series") Integer sets,
            @NotNull @Min(1) @Max(100) Integer repsMin,
            @NotNull @Min(1) @Max(100) Integer repsMax,
            @Min(0) @Max(600) Integer restSeconds,
            @DecimalMin("0") @DecimalMax("999") BigDecimal targetWeightKg) {
    }

    public record RoutineRequest(
            @NotBlank(message = "Ponle un nombre a la rutina") @Size(max = 80, message = "Nombre demasiado largo") String name,
            @Size(max = 300, message = "Descripción demasiado larga") String description,
            @NotNull(message = "Elige el objetivo") Goal goal,
            @NotNull(message = "Elige el nivel") Level level,
            @NotNull @Min(value = 1, message = "Al menos 1 día") @Max(value = 7, message = "Como mucho 7 días") Integer daysPerWeek,
            @NotEmpty(message = "Añade al menos un ejercicio") @Size(max = 20, message = "Como mucho 20 ejercicios")
            List<@Valid RoutineExerciseRequest> exercises) {
    }

    public record WorkoutSetRequest(
            @NotNull Long exerciseId,
            @NotNull @Min(1) @Max(20) Integer setNumber,
            @NotNull @DecimalMin("0") @DecimalMax("999") BigDecimal weightKg,
            @NotNull @Min(0) @Max(200) Integer reps) {
    }

    public record WorkoutRequest(
            Long routineId,
            @Size(max = 80) String name,
            @NotNull(message = "Falta la hora de inicio") LocalDateTime startedAt,
            LocalDateTime finishedAt,
            @Size(max = 300) String notes,
            @NotEmpty(message = "Marca al menos una serie hecha") @Size(max = 200)
            List<@Valid WorkoutSetRequest> sets) {
    }

    public record SetDto(int setNumber, BigDecimal weightKg, int reps) {
    }

    public record WorkoutExerciseDto(Long exerciseId, String name, String muscleLabel, boolean usesWeight,
                                     List<SetDto> sets, String bestSet) {
    }

    public record WorkoutDto(Long id, Long routineId, String routineName, String name, LocalDateTime startedAt,
                             LocalDateTime finishedAt, long durationMinutes, String notes, int totalSets,
                             int totalReps, double volumeKg, List<WorkoutExerciseDto> exercises,
                             List<String> records, List<MuscleLoadDto> muscles) {
    }

    /** Últimas series de un ejercicio y el mejor 1RM estimado de siempre (para avisar de récords en directo). */
    public record LastSetsDto(Long exerciseId, LocalDateTime date, List<SetDto> sets, double bestOneRepMax) {
    }

    public record WeekDto(LocalDate weekStart, int workouts, double volumeKg) {
    }

    public record RecordDto(Long exerciseId, String name, BigDecimal weightKg, int reps, double oneRepMax,
                            LocalDateTime date) {
    }

    public record MuscleSetsDto(String muscle, int sets) {
    }

    /**
     * Trabajo de un grupo muscular: series del ejercicio en que es el músculo principal, más media
     * serie cuando es secundario. muscle es el nombre del enum (PECHO, ESPALDA…) para el mapa del cuerpo.
     */
    public record MuscleLoadDto(String muscle, String label, double sets) {
    }

    /** Un día del registro semanal. */
    public record DayDto(LocalDate date, int workouts, int sets, double volumeKg, long minutes, List<String> names) {
    }

    /** Totales de una semana, para comparar con la anterior. */
    public record WeekTotalsDto(int workouts, int sets, double volumeKg, long minutes) {
    }

    /**
     * Registro semanal del socio: qué ha entrenado de lunes a domingo, qué músculos ha trabajado,
     * cómo va frente a la semana anterior y frente a su objetivo (días disponibles del perfil).
     */
    public record WeekSummaryDto(LocalDate weekStart, boolean current, List<DayDto> days, WeekTotalsDto totals,
                                 WeekTotalsDto previous, List<MuscleLoadDto> muscles, List<String> records,
                                 Integer goalDays, List<WorkoutDto> workouts) {
    }

    /**
     * Lo que el socio ha hecho en un ejercicio (pestaña «Ejercicios»): entrenos, series, mejor marca
     * (1RM estimado y la serie que lo dio), máximo de repeticiones y la última vez.
     */
    public record ExerciseHistoryDto(Long exerciseId, int sessions, int sets, Double bestOneRepMax,
            BigDecimal bestWeightKg, Integer bestReps, int maxReps, LocalDateTime lastDate) {
    }

    /** Una sesión en la gráfica de progreso de un ejercicio. */
    public record ProgressPointDto(LocalDateTime date, double oneRepMax, BigDecimal bestWeightKg, int bestReps,
            double volumeKg, int sets) {
    }

    public record StatsDto(long totalWorkouts, int thisWeek, int weekStreak, double totalVolumeKg,
                           List<WeekDto> weeks, List<RecordDto> records, List<MuscleSetsDto> muscles30d) {
    }
}
