package com.pulso.training.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;
import com.pulso.training.Equipment;
import com.pulso.training.Mechanics;
import com.pulso.training.MuscleGroup;
import com.pulso.training.engine.RoutineModel.*;

import java.time.LocalDateTime;
import java.util.*;

import org.junit.jupiter.api.Test;

/** Ajustes de rutinas y recomendación de rutinas nuevas. */
class RoutineRecommenderTests {

    private static ExerciseInfo ex(long id, String name, MuscleGroup m, Equipment eq, Mechanics mech, Impact impact,
                                   BodyZone... zones) {
        return new ExerciseInfo(id, name, m, Set.of(), eq, mech, Level.PRINCIPIANTE, impact,
                zones.length == 0 ? EnumSet.noneOf(BodyZone.class) : EnumSet.copyOf(Arrays.asList(zones)));
    }

    private static final ExerciseInfo BENCH = ex(1, "Press banca", MuscleGroup.PECHO, Equipment.BARRA, Mechanics.COMPUESTO, Impact.BAJO, BodyZone.HOMBRO);
    private static final ExerciseInfo DB_PRESS = ex(2, "Press con mancuernas", MuscleGroup.PECHO, Equipment.MANCUERNAS, Mechanics.COMPUESTO, Impact.BAJO);
    private static final ExerciseInfo SQUAT = ex(3, "Sentadilla", MuscleGroup.CUADRICEPS, Equipment.BARRA, Mechanics.COMPUESTO, Impact.MEDIO, BodyZone.RODILLA);
    private static final ExerciseInfo LEG_PRESS = ex(4, "Prensa", MuscleGroup.CUADRICEPS, Equipment.MAQUINA, Mechanics.COMPUESTO, Impact.BAJO);
    private static final ExerciseInfo ROW = ex(5, "Remo con barra", MuscleGroup.ESPALDA, Equipment.BARRA, Mechanics.COMPUESTO, Impact.BAJO);
    private static final ExerciseInfo JUMPS = ex(6, "Saltos al cajón", MuscleGroup.CUADRICEPS, Equipment.PESO_CORPORAL, Mechanics.COMPUESTO, Impact.ALTO, BodyZone.TOBILLO);
    private static final ExerciseInfo BIKE = ex(7, "Bici estática", MuscleGroup.CARDIO, Equipment.CARDIO, Mechanics.COMPUESTO, Impact.BAJO);
    private static final ExerciseInfo FLY = ex(8, "Aperturas", MuscleGroup.PECHO, Equipment.MANCUERNAS, Mechanics.AISLAMIENTO, Impact.BAJO);

    private static final List<ExerciseInfo> LIBRARY = List.of(BENCH, DB_PRESS, SQUAT, LEG_PRESS, ROW, JUMPS, BIKE, FLY);
    private static final Settings SETTINGS = new Settings(0.5, 12, 25, 3, 3);

    private final RoutineRecommender engine = new RoutineRecommender(LIBRARY, SETTINGS);

    private static Profile profile(Goal goal, Double height, Double weight, BodyZone... injuries) {
        return new Profile(goal, Level.INTERMEDIO, 4,
                injuries.length == 0 ? EnumSet.noneOf(BodyZone.class) : EnumSet.copyOf(Arrays.asList(injuries)), height, weight);
    }

    private static RoutineInfo routine(long id, Long template, PlannedExercise... items) {
        return new RoutineInfo(id, "Rutina " + id, Goal.GANAR_MUSCULO, Level.INTERMEDIO, 3, template, List.of(items));
    }

    private static Session session(int daysAgo, long exerciseId, double weight, int... reps) {
        List<SetLog> sets = Arrays.stream(reps).mapToObj(r -> new SetLog(weight, r)).toList();
        return new Session(LocalDateTime.now().minusDays(daysAgo), 1L, Map.of(exerciseId, sets));
    }

    @Test
    void suggestsMoreWeightWhenTopOfRangeTwice() {
        RoutineInfo r = routine(1, null, new PlannedExercise(10, BENCH, 3, 8, 10, 60.0),
                new PlannedExercise(11, ROW, 3, 8, 10, null), new PlannedExercise(12, LEG_PRESS, 3, 8, 10, null));
        List<Session> history = List.of(session(2, 1, 60, 10, 10, 11), session(5, 1, 60, 10, 10, 10));

        List<Adjustment> out = engine.adjustments(profile(Goal.GANAR_MUSCULO, 178.0, 80.0), List.of(r), history);

        Adjustment up = out.stream().filter(a -> a.kind() == Kind.SUBIR_PESO).findFirst().orElseThrow();
        assertThat(up.change().newWeight()).isEqualTo(62.5);
        assertThat(up.exerciseName()).isEqualTo("Press banca");
    }

    @Test
    void suggestsLessWeightWhenBelowMinimum() {
        RoutineInfo r = routine(1, null, new PlannedExercise(10, LEG_PRESS, 3, 8, 12, 100.0),
                new PlannedExercise(11, ROW, 3, 8, 12, null), new PlannedExercise(12, BENCH, 3, 8, 12, null));
        List<Session> history = List.of(session(2, 4, 100, 5, 6, 5), session(6, 4, 100, 6, 5, 7));

        Adjustment down = engine.adjustments(profile(Goal.GANAR_MUSCULO, 170.0, 70.0), List.of(r), history).stream()
                .filter(a -> a.kind() == Kind.BAJAR_PESO).findFirst().orElseThrow();

        assertThat(down.change().newWeight()).isEqualTo(90.0);
    }

    @Test
    void swapsExercisesThatLoadAnInjury() {
        RoutineInfo r = routine(1, null, new PlannedExercise(10, SQUAT, 3, 8, 12, null),
                new PlannedExercise(11, ROW, 3, 8, 12, null), new PlannedExercise(12, BENCH, 3, 8, 12, null));

        List<Adjustment> out = engine.adjustments(profile(Goal.GANAR_MUSCULO, 175.0, 75.0, BodyZone.RODILLA), List.of(r), List.of());

        Adjustment swap = out.stream().filter(a -> a.kind() == Kind.CAMBIAR_EJERCICIO).findFirst().orElseThrow();
        assertThat(swap.exerciseName()).isEqualTo("Sentadilla");
        assertThat(swap.change().newExerciseName()).isEqualTo("Prensa");
    }

    @Test
    void avoidsHighImpactWithHighBmi() {
        RoutineInfo r = routine(1, null, new PlannedExercise(10, JUMPS, 3, 10, 15, null),
                new PlannedExercise(11, ROW, 3, 10, 15, null), new PlannedExercise(12, BENCH, 3, 10, 15, null));

        // 170 cm y 100 kg → IMC 34,6
        List<Adjustment> out = engine.adjustments(profile(Goal.PERDER_PESO, 170.0, 100.0), List.of(r), List.of());

        assertThat(out).anyMatch(a -> a.kind() == Kind.CAMBIAR_EJERCICIO && a.exerciseName().equals("Saltos al cajón")
                && !a.change().newExerciseName().equals("Saltos al cajón"));
        assertThat(out).anyMatch(a -> a.kind() == Kind.ANADIR_EJERCICIO && a.exerciseName().equals("Bici estática"));
    }

    @Test
    void addsMissingLegWork() {
        RoutineInfo r = routine(1, null, new PlannedExercise(10, BENCH, 4, 8, 12, null), new PlannedExercise(11, ROW, 4, 8, 12, null));

        List<Adjustment> out = engine.adjustments(profile(Goal.GANAR_MUSCULO, 180.0, 75.0), List.of(r), List.of());

        assertThat(out).anyMatch(a -> a.kind() == Kind.ANADIR_EJERCICIO && a.reasons().get(0).contains("pierna"));
    }

    @Test
    void detectsStagnationAndProposesVariation() {
        RoutineInfo r = routine(1, null, new PlannedExercise(10, BENCH, 3, 6, 12, 70.0),
                new PlannedExercise(11, ROW, 3, 6, 12, null), new PlannedExercise(12, LEG_PRESS, 3, 6, 12, null));
        List<Session> history = new ArrayList<>();
        for (int i = 0; i < 6; i++) history.add(session(2 + 3 * i, 1, 70, 8, 8, 7));

        Adjustment swap = engine.adjustments(profile(Goal.GANAR_MUSCULO, 180.0, 80.0), List.of(r), history).stream()
                .filter(a -> a.kind() == Kind.CAMBIAR_EJERCICIO).findFirst().orElseThrow();

        assertThat(swap.change().newExerciseName()).isEqualTo("Press con mancuernas");
        assertThat(swap.reasons().get(0)).contains("estancado");
    }

    @Test
    void recommendsTemplatesThatComplementAndFitTheGoal() {
        RoutineInfo mine = routine(1, null, new PlannedExercise(10, BENCH, 4, 8, 12, null), new PlannedExercise(11, ROW, 4, 8, 12, null));
        RoutineInfo legs = new RoutineInfo(100, "Pierna", Goal.GANAR_MUSCULO, Level.INTERMEDIO, 2, null,
                List.of(new PlannedExercise(1000, LEG_PRESS, 4, 8, 12, null), new PlannedExercise(1001, SQUAT, 4, 8, 12, null)));
        RoutineInfo cardio = new RoutineInfo(101, "Cardio suave", Goal.BIENESTAR, Level.PRINCIPIANTE, 5, null,
                List.of(new PlannedExercise(1002, BIKE, 1, 20, 30, null)));

        Result result = engine.recommend(profile(Goal.GANAR_MUSCULO, 180.0, 75.0), List.of(mine), List.of(),
                List.of(cardio, legs), List.of(), Set.of(), 4, null);

        assertThat(result.routines().get(0).name()).isEqualTo("Pierna");
        assertThat(result.routines().get(0).reasons()).anyMatch(s -> s.contains("pierna"));
        assertThat(result.alpha()).isEqualTo(1.0);
    }

    @Test
    void collaborativePartUsesSimilarMembersOutcomes() {
        RoutineInfo a = new RoutineInfo(100, "A", Goal.GANAR_MUSCULO, Level.INTERMEDIO, 3, null,
                List.of(new PlannedExercise(1, BENCH, 3, 8, 12, null), new PlannedExercise(2, LEG_PRESS, 3, 8, 12, null)));
        RoutineInfo b = new RoutineInfo(101, "B", Goal.GANAR_MUSCULO, Level.INTERMEDIO, 3, null,
                List.of(new PlannedExercise(3, DB_PRESS, 3, 8, 12, null), new PlannedExercise(4, ROW, 3, 8, 12, null)));
        Profile me = profile(Goal.GANAR_MUSCULO, 180.0, 80.0);
        List<OtherMember> others = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            others.add(new OtherMember(10 + i, me, Map.of(
                    100L, new Outcome(20, 0.8, 0.0),     // la dejaron y no progresaron
                    101L, new Outcome(30, 3.0, 0.15)))); // constancia y +15 %
        }
        List<Session> history = new ArrayList<>();
        for (int i = 0; i < 12; i++) history.add(session(i + 1, 1, 50, 10));

        Result result = engine.recommend(me, List.of(), history, List.of(a, b), others, Set.of(), 4, null);

        assertThat(result.alpha()).isEqualTo(0.5);
        assertThat(result.routines().get(0).name()).isEqualTo("B");
        assertThat(result.routines().get(0).collaborativeScore()).isGreaterThan(0.9);
        assertThat(result.neighborsFound()).isEqualTo(4);
    }

    @Test
    void hiddenSuggestionsDoNotComeBack() {
        RoutineInfo r = routine(1, null, new PlannedExercise(10, BENCH, 4, 8, 12, null), new PlannedExercise(11, ROW, 4, 8, 12, null));
        Profile p = profile(Goal.GANAR_MUSCULO, 180.0, 75.0);
        Result first = engine.recommend(p, List.of(r), List.of(), List.of(), List.of(), Set.of(), 4, null);
        Set<String> hidden = new HashSet<>();
        first.adjustments().forEach(a -> hidden.add(a.key()));

        Result second = engine.recommend(p, List.of(r), List.of(), List.of(), List.of(), hidden, 4, null);

        assertThat(first.adjustments()).isNotEmpty();
        assertThat(second.adjustments()).isEmpty();
    }

    @Test
    void bmiIsComputedFromHeightAndWeight() {
        assertThat(profile(Goal.BIENESTAR, 180.0, 81.0).bmi()).isCloseTo(25.0, org.assertj.core.data.Offset.offset(0.01));
        assertThat(RoutineRecommender.bmiLabel(31.0)).isEqualTo("Obesidad");
        assertThat(profile(Goal.BIENESTAR, null, 81.0).bmi()).isNull();
    }
}
