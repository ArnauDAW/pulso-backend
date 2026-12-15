package com.pulso.training.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.Experience;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;
import com.pulso.fitness.Sex;
import com.pulso.training.Equipment;
import com.pulso.training.Mechanics;
import com.pulso.training.MuscleGroup;
import com.pulso.training.engine.ClientProfiler.*;
import com.pulso.training.engine.RoutineModel.*;

import java.util.*;

import org.junit.jupiter.api.Test;

/** Tipo de cliente según la encuesta y adaptación de plantillas. */
class ClientProfilerTests {

    private static ExerciseInfo ex(long id, String name, MuscleGroup m, Mechanics mech, Level level, Impact impact,
                                   BodyZone... zones) {
        return new ExerciseInfo(id, name, m, Set.of(), Equipment.MAQUINA, mech, level, impact,
                zones.length == 0 ? EnumSet.noneOf(BodyZone.class) : EnumSet.copyOf(Arrays.asList(zones)));
    }

    private static final ExerciseInfo SQUAT = ex(1, "Sentadilla", MuscleGroup.CUADRICEPS, Mechanics.COMPUESTO, Level.INTERMEDIO, Impact.MEDIO, BodyZone.RODILLA);
    private static final ExerciseInfo LEG_PRESS = ex(2, "Prensa", MuscleGroup.CUADRICEPS, Mechanics.COMPUESTO, Level.PRINCIPIANTE, Impact.BAJO);
    private static final ExerciseInfo JUMPS = ex(3, "Saltos al cajón", MuscleGroup.CUADRICEPS, Mechanics.COMPUESTO, Level.INTERMEDIO, Impact.ALTO);
    private static final ExerciseInfo BENCH = ex(4, "Press banca", MuscleGroup.PECHO, Mechanics.COMPUESTO, Level.PRINCIPIANTE, Impact.BAJO);
    private static final ExerciseInfo FLY = ex(5, "Aperturas", MuscleGroup.PECHO, Mechanics.AISLAMIENTO, Level.PRINCIPIANTE, Impact.BAJO);
    private static final ExerciseInfo CURL = ex(6, "Curl", MuscleGroup.BICEPS, Mechanics.AISLAMIENTO, Level.PRINCIPIANTE, Impact.BAJO);
    private static final ExerciseInfo ROW = ex(7, "Remo", MuscleGroup.ESPALDA, Mechanics.COMPUESTO, Level.PRINCIPIANTE, Impact.BAJO);

    private final ClientProfiler profiler = new ClientProfiler(List.of(SQUAT, LEG_PRESS, JUMPS, BENCH, FLY, CURL, ROW));

    private static Profile profile(Goal goal, Level level, Integer age, Double weight, Experience exp, Integer minutes,
                                   BodyZone... injuries) {
        return new Profile(goal, level, 3,
                injuries.length == 0 ? EnumSet.noneOf(BodyZone.class) : EnumSet.copyOf(Arrays.asList(injuries)),
                175.0, weight, age, Sex.HOMBRE, exp, minutes);
    }

    private static RoutineInfo template(PlannedExercise... items) {
        return new RoutineInfo(100, "Full body", Goal.GANAR_MUSCULO, Level.INTERMEDIO, 3, null, List.of(items));
    }

    @Test
    void classifiesByHealthBeforeGoal() {
        assertThat(ClientProfiler.prescribe(profile(Goal.GANAR_MUSCULO, Level.AVANZADO, 67, 75.0, Experience.MAS_2_ANOS, 60)).type())
                .isEqualTo(ClientType.MAYOR);
        assertThat(ClientProfiler.prescribe(profile(Goal.GANAR_MUSCULO, Level.INTERMEDIO, 35, 100.0, Experience.HASTA_2_ANOS, 60)).type())
                .isEqualTo(ClientType.CONTROL_PESO);
        assertThat(ClientProfiler.prescribe(profile(Goal.GANAR_MUSCULO, Level.INTERMEDIO, 16, 65.0, Experience.HASTA_2_ANOS, 60)).type())
                .isEqualTo(ClientType.JOVEN);
        assertThat(ClientProfiler.prescribe(profile(Goal.GANAR_MUSCULO, Level.INTERMEDIO, 30, 75.0, Experience.NUNCA, 60)).type())
                .isEqualTo(ClientType.INICIACION);
        Prescription muscle = ClientProfiler.prescribe(profile(Goal.GANAR_MUSCULO, Level.AVANZADO, 30, 80.0, Experience.MAS_2_ANOS, 60));
        assertThat(muscle.type()).isEqualTo(ClientType.MUSCULO);
        assertThat(muscle.repsMin()).isEqualTo(6);
    }

    @Test
    void sameTemplateIsAdaptedDifferentlyForEachClient() {
        RoutineInfo t = template(new PlannedExercise(1, SQUAT, 4, 6, 8, null), new PlannedExercise(2, JUMPS, 3, 8, 10, null),
                new PlannedExercise(3, BENCH, 4, 6, 8, null));

        Profile senior = profile(Goal.BIENESTAR, Level.PRINCIPIANTE, 68, 70.0, Experience.NUNCA, 60, BodyZone.RODILLA);
        AdaptedRoutine forSenior = profiler.adapt(t, senior, ClientProfiler.prescribe(senior));
        // Sentadilla (rodilla) y saltos (impacto alto) pasan a prensa; las series bajan a 3 y las reps suben
        assertThat(forSenior.exercises()).extracting(AdaptedExercise::name).contains("Prensa").doesNotContain("Sentadilla", "Saltos al cajón");
        assertThat(forSenior.exercises()).allMatch(x -> x.sets() <= 3 && x.repsMin() >= 12);

        Profile athlete = profile(Goal.GANAR_MUSCULO, Level.AVANZADO, 28, 80.0, Experience.MAS_2_ANOS, 90);
        AdaptedRoutine forAthlete = profiler.adapt(t, athlete, ClientProfiler.prescribe(athlete));
        assertThat(forAthlete.exercises()).extracting(AdaptedExercise::name).containsExactly("Sentadilla", "Saltos al cajón", "Press banca");
        assertThat(forAthlete.swapped()).isZero();
    }

    @Test
    void trimsIsolationWorkToFitTheSessionTime() {
        RoutineInfo t = template(new PlannedExercise(1, LEG_PRESS, 4, 8, 12, null), new PlannedExercise(2, BENCH, 4, 8, 12, null),
                new PlannedExercise(3, ROW, 4, 8, 12, null), new PlannedExercise(4, FLY, 4, 10, 12, null),
                new PlannedExercise(5, CURL, 4, 10, 12, null));
        Profile p = profile(Goal.GANAR_MUSCULO, Level.INTERMEDIO, 30, 75.0, Experience.HASTA_2_ANOS, 30);

        AdaptedRoutine out = profiler.adapt(t, p, ClientProfiler.prescribe(p));

        assertThat(out.estimatedMinutes()).isLessThanOrEqualTo(30);
        assertThat(out.exercises()).extracting(AdaptedExercise::name).contains("Prensa", "Press banca", "Remo");
        assertThat(out.removed()).isPositive();
    }
}
