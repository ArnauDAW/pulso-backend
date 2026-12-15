package com.pulso.training.engine;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;
import com.pulso.training.Mechanics;
import com.pulso.training.MuscleGroup;
import com.pulso.training.MuscleGroup.Region;
import com.pulso.training.engine.RoutineModel.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Recomendador de rutinas de PULSO. Antes de nada clasifica al socio con su encuesta
 * ({@link ClientProfiler}: tipo de cliente y pauta de series, repeticiones, descanso e impacto).
 * Dos partes:
 *
 * <p><b>1. Ajustes de las rutinas activas</b> (reglas explicables sobre el historial de series):
 * <ul>
 *   <li>Sobrecarga progresiva: si en las 2 últimas sesiones llegó al tope de repeticiones en todas
 *       las series, sube el peso (+5 kg en compuestos de pierna, +2,5 kg en el resto).</li>
 *   <li>Si en las 2 últimas sesiones se quedó por debajo del mínimo, baja un 10 %.</li>
 *   <li>Estancamiento: si el 1RM estimado (Epley) de las 3 últimas sesiones no supera al de las 3
 *       anteriores, propone una variante del mismo grupo muscular.</li>
 *   <li>Lesiones e IMC: cambia ejercicios que cargan una zona lesionada, o de alto impacto con IMC ≥ 30.</li>
 *   <li>Equilibrio: si a sus rutinas les falta pierna, empuje o tirón (o cardio para perder peso),
 *       o el empuje dobla al tirón, propone añadir un ejercicio.</li>
 *   <li>Repeticiones fuera del rango de su objetivo.</li>
 * </ul>
 *
 * <p><b>2. Rutinas nuevas</b> (híbrido): puntuación = α·contenido + (1−α)·colaborativa.
 * <ul>
 *   <li>Contenido: objetivo, nivel, días disponibles, IMC (peso y altura), encaje con su tipo de
 *       cliente (cuánto hay que cambiar para adaptarla), y cuánto complementa a
 *       las rutinas que ya tiene (grupos que no entrena y pocos ejercicios repetidos). Las lesiones
 *       penalizan.</li>
 *   <li>Colaborativa: socios parecidos (objetivo, nivel, IMC, edad, sexo, días y plantillas en común) que usan
 *       esa plantilla; se mide cuánto la siguieron (entrenos por semana) y cuánto progresaron.</li>
 *   <li>α(n) = 1 − (1 − α<sub>base</sub>) · min(1, n / n<sub>0</sub>), con n = entrenos registrados.</li>
 * </ul>
 */
public final class RoutineRecommender {

    /** Rango de repeticiones de cada objetivo. */
    static int[] repRange(Goal goal) {
        return switch (goal) {
            case GANAR_MUSCULO -> new int[] { 6, 12 };
            case RESISTENCIA -> new int[] { 12, 20 };
            case PERDER_PESO, FLEXIBILIDAD, BIENESTAR -> new int[] { 10, 15 };
        };
    }

    private static final Map<Region, MuscleGroup> MAIN_MUSCLE = Map.of(
            Region.PIERNA, MuscleGroup.CUADRICEPS,
            Region.TIRON, MuscleGroup.ESPALDA,
            Region.EMPUJE, MuscleGroup.PECHO,
            Region.CARDIO, MuscleGroup.CARDIO,
            Region.CORE, MuscleGroup.CORE);

    private static final Map<Region, String> REGION_LABEL = Map.of(
            Region.PIERNA, "pierna",
            Region.TIRON, "tirón (espalda y bíceps)",
            Region.EMPUJE, "empuje (pecho, hombro y tríceps)",
            Region.CARDIO, "cardio",
            Region.CORE, "core");

    private final List<ExerciseInfo> library;
    private final Settings settings;

    public RoutineRecommender(List<ExerciseInfo> library, Settings settings) {
        this.library = List.copyOf(library);
        this.settings = settings;
    }

    // =====================================================================================
    // Entrada principal
    // =====================================================================================

    /**
     * @param hidden claves de sugerencias que el socio ya aplicó o descartó hace poco
     * @param alphaOverride α base para el simulador del panel (null = el de los ajustes)
     */
    public Result recommend(Profile profile, List<RoutineInfo> activeRoutines, List<Session> history,
                            List<RoutineInfo> templates, List<OtherMember> others, Set<String> hidden,
                            int limit, Double alphaOverride) {
        int n = history.size();
        double alphaBase = alphaOverride != null ? alphaOverride : settings.alphaBase();
        double alpha = n == 0 ? 1.0
                : 1.0 - (1.0 - alphaBase) * Math.min(1.0, n / (double) Math.max(1, settings.coldStartWorkouts()));
        boolean coldStart = n < settings.coldStartWorkouts();
        Double bmi = profile == null ? null : profile.bmi();

        List<Adjustment> adjustments = profile == null ? List.of()
                : adjustments(profile, activeRoutines, history).stream()
                        .filter(a -> !hidden.contains(a.key()))
                        .toList();

        List<RoutineSuggestion> routines = new ArrayList<>();
        int neighborsFound = 0;
        if (profile != null) {
            List<Neighbor> neighbors = neighbors(profile, activeRoutines, others);
            neighborsFound = neighbors.size();
            routines = suggestRoutines(profile, activeRoutines, templates, neighbors, alpha, limit);
        }
        return new Result(alpha, n, coldStart, bmi, bmiLabel(bmi), profile != null && bmi != null,
                neighborsFound, adjustments, routines, profile == null ? null : ClientProfiler.prescribe(profile));
    }

    static String bmiLabel(Double bmi) {
        if (bmi == null) return null;
        if (bmi < 18.5) return "Bajo peso";
        if (bmi < 25) return "Peso saludable";
        if (bmi < 30) return "Sobrepeso";
        return "Obesidad";
    }

    // =====================================================================================
    // 1. Ajustes de las rutinas activas
    // =====================================================================================

    List<Adjustment> adjustments(Profile profile, List<RoutineInfo> active, List<Session> history) {
        // Historial por ejercicio, de la sesión más reciente a la más antigua
        Map<Long, List<List<SetLog>>> byExercise = new HashMap<>();
        history.stream()
                .sorted(Comparator.comparing(Session::date).reversed())
                .forEach(s -> s.setsByExercise().forEach((exerciseId, sets) -> {
                    if (!sets.isEmpty()) byExercise.computeIfAbsent(exerciseId, k -> new ArrayList<>()).add(sets);
                }));

        Double bmi = profile.bmi();
        List<Adjustment> result = new ArrayList<>();

        for (RoutineInfo routine : active) {
            // Ejercicios de la rutina y alternativas ya propuestas (para no proponer dos veces la misma)
            Set<Long> inRoutine = routine.exercises().stream().map(p -> p.exercise().id()).collect(Collectors.toCollection(HashSet::new));
            List<Adjustment> forRoutine = new ArrayList<>();
            boolean repsSuggested = false;

            for (PlannedExercise planned : routine.exercises()) {
                ExerciseInfo ex = planned.exercise();
                List<List<SetLog>> sessions = byExercise.getOrDefault(ex.id(), List.of());

                // Lesión
                Set<BodyZone> hurt = intersect(ex.zones(), profile.injuries());
                if (!hurt.isEmpty()) {
                    alternative(ex, profile, inRoutine, true).ifPresent(alt -> forRoutine.add(swap(routine, planned, alt, 100,
                            "Carga " + zoneList(hurt) + " y en tu perfil indicas molestias ahí",
                            alt.name() + " trabaja " + alt.muscle().getLabel().toLowerCase() + " sin cargar esa zona")));
                    continue;
                }

                // Impacto con IMC alto
                if (bmi != null && bmi >= 30 && ex.impact() == Impact.ALTO) {
                    alternative(ex, profile, inRoutine, true)
                            .filter(alt -> alt.impact() != Impact.ALTO)
                            .ifPresent(alt -> forRoutine.add(swap(routine, planned, alt, 90,
                                    String.format(Locale.forLanguageTag("es"), "Con tu IMC (%.1f) conviene reducir el impacto en las articulaciones", bmi),
                                    alt.name() + " es de impacto " + alt.impact().name().toLowerCase())));
                    continue;
                }

                if (ex.usesWeight() && sessions.size() >= 2) {
                    List<SetLog> last = sessions.get(0);
                    List<SetLog> previous = sessions.get(1);
                    double working = last.stream().mapToDouble(SetLog::weight).max().orElse(0);

                    // Sobrecarga progresiva
                    if (working > 0 && allAtLeast(last, planned.repsMax()) && allAtLeast(previous, planned.repsMax())
                            && previous.stream().mapToDouble(SetLog::weight).max().orElse(0) >= working - 0.01) {
                        double step = ex.muscle().isLowerBody() && ex.mechanics() == Mechanics.COMPUESTO ? 5 : 2.5;
                        double next = roundTo(working + step, 2.5);
                        forRoutine.add(new Adjustment(
                                key(Kind.SUBIR_PESO, planned.routineExerciseId(), next), Kind.SUBIR_PESO, routine.id(),
                                routine.name(), planned.routineExerciseId(), ex.id(), ex.name(),
                                "Sube " + ex.name() + " a " + fmt(next) + " kg",
                                List.of("Las 2 últimas veces hiciste " + planned.repsMax() + " repeticiones o más en todas las series con "
                                                + fmt(working) + " kg",
                                        "Es el tope de tu rango (" + planned.repsMin() + "–" + planned.repsMax() + "): toca sobrecarga progresiva"),
                                new Change(next, null, null, null, null, null), 80));
                        continue;
                    }

                    // Demasiado peso
                    if (working > 0 && mostlyBelow(last, planned.repsMin()) && mostlyBelow(previous, planned.repsMin())) {
                        double next = Math.max(0, roundTo(working * 0.9, 2.5));
                        if (next < working) {
                            forRoutine.add(new Adjustment(
                                    key(Kind.BAJAR_PESO, planned.routineExerciseId(), next), Kind.BAJAR_PESO, routine.id(),
                                    routine.name(), planned.routineExerciseId(), ex.id(), ex.name(),
                                    "Baja " + ex.name() + " a " + fmt(next) + " kg",
                                    List.of("En las 2 últimas sesiones no llegaste a " + planned.repsMin() + " repeticiones en casi ninguna serie con "
                                                    + fmt(working) + " kg",
                                            "Con un 10 % menos podrás hacer el rango completo con buena técnica"),
                                    new Change(next, null, null, null, null, null), 70));
                            continue;
                        }
                    }

                    // Estancamiento
                    if (sessions.size() >= 6) {
                        double recent = bestOneRm(sessions.subList(0, 3));
                        double before = bestOneRm(sessions.subList(3, 6));
                        if (before > 0 && recent <= before * 1.01) {
                            Optional<ExerciseInfo> alt = variation(ex, profile, inRoutine);
                            if (alt.isPresent()) {
                                forRoutine.add(swap(routine, planned, alt.get(), 60,
                                        "Tu 1RM estimado lleva 6 sesiones estancado en unos " + fmt(roundTo(recent, 0.5)) + " kg",
                                        "Una variante (" + alt.get().name() + ") da un estímulo nuevo y suele desbloquear el progreso"));
                                continue;
                            }
                        }
                    }
                }

                // Repeticiones fuera del rango del objetivo (una por rutina)
                if (!repsSuggested && ex.usesWeight() && ex.mechanics() == Mechanics.COMPUESTO && ex.muscle() != MuscleGroup.CORE) {
                    int[] range = repRange(profile.goal());
                    int overlap = Math.min(planned.repsMax(), range[1]) - Math.max(planned.repsMin(), range[0]);
                    int width = Math.max(1, planned.repsMax() - planned.repsMin());
                    if (overlap < width / 2.0) {
                        repsSuggested = true;
                        forRoutine.add(new Adjustment(
                                key(Kind.AJUSTAR_REPETICIONES, planned.routineExerciseId(), range[0] * 100 + range[1]),
                                Kind.AJUSTAR_REPETICIONES, routine.id(), routine.name(), planned.routineExerciseId(),
                                ex.id(), ex.name(),
                                ex.name() + ": " + range[0] + "–" + range[1] + " repeticiones",
                                List.of("Ahora la haces a " + planned.repsMin() + "–" + planned.repsMax() + " repeticiones",
                                        "Para «" + profile.goal().getLabel().toLowerCase() + "» funciona mejor " + range[0] + "–" + range[1]),
                                new Change(null, null, null, range[0], range[1], null), 40));
                    }
                }
            }
            forRoutine.sort(Comparator.comparingInt(Adjustment::priority).reversed());
            result.addAll(forRoutine.stream().limit(Math.max(1, settings.maxPerGoal())).toList());
        }

        result.addAll(balance(profile, active));
        result.sort(Comparator.comparingInt(Adjustment::priority).reversed());
        return result;
    }

    /** Ejercicios que faltan para equilibrar el conjunto de rutinas activas. */
    private List<Adjustment> balance(Profile profile, List<RoutineInfo> active) {
        if (active.isEmpty()) return List.of();
        Map<Region, Integer> sets = setsByRegion(active.stream().flatMap(r -> r.exercises().stream()).toList());
        Set<Long> used = active.stream().flatMap(r -> r.exercises().stream()).map(p -> p.exercise().id()).collect(Collectors.toCollection(HashSet::new));
        RoutineInfo target = active.stream()
                .min(Comparator.comparingInt((RoutineInfo r) -> r.exercises().stream().mapToInt(PlannedExercise::sets).sum()))
                .orElseThrow();

        List<Adjustment> out = new ArrayList<>();
        boolean strengthGoal = profile.goal() == Goal.GANAR_MUSCULO || profile.goal() == Goal.PERDER_PESO
                || profile.goal() == Goal.RESISTENCIA;
        if (strengthGoal) {
            for (Region region : List.of(Region.PIERNA, Region.TIRON, Region.EMPUJE)) {
                if (sets.getOrDefault(region, 0) == 0) {
                    pick(MAIN_MUSCLE.get(region), profile, used).ifPresent(ex -> out.add(add(target, ex, profile, 50,
                            "Ninguna de tus rutinas activas trabaja " + REGION_LABEL.get(region),
                            "Un cuerpo equilibrado previene lesiones y mejora el resto de ejercicios")));
                }
            }
            int push = sets.getOrDefault(Region.EMPUJE, 0);
            int pull = sets.getOrDefault(Region.TIRON, 0);
            if (pull > 0 && push >= pull * 2) {
                pick(MuscleGroup.ESPALDA, profile, used).ifPresent(ex -> out.add(add(target, ex, profile, 45,
                        "Haces " + push + " series de empuje por " + pull + " de tirón",
                        "Compensar con espalda protege los hombros y mejora la postura")));
            }
        }
        if (profile.goal() == Goal.PERDER_PESO && sets.getOrDefault(Region.CARDIO, 0) == 0) {
            Double bmi = profile.bmi();
            library.stream()
                    .filter(e -> e.muscle() == MuscleGroup.CARDIO && !used.contains(e.id()))
                    .filter(e -> intersect(e.zones(), profile.injuries()).isEmpty())
                    .filter(e -> bmi == null || bmi < 30 || e.impact() == Impact.BAJO)
                    .min(Comparator.comparingInt(e -> e.impact().ordinal()))
                    .ifPresent(ex -> out.add(add(target, ex, profile, 55,
                            "Tu objetivo es perder peso y tus rutinas no tienen cardio",
                            bmi != null && bmi >= 30 ? "Es de bajo impacto, adecuado para tu IMC" : "Un bloque final de cardio suma gasto calórico")));
        }
        return out;
    }

    // =====================================================================================
    // 2. Rutinas nuevas (híbrido)
    // =====================================================================================

    record Neighbor(OtherMember member, double similarity) {
    }

    /** Socios parecidos: objetivo, nivel, IMC, días disponibles y plantillas en común. */
    List<Neighbor> neighbors(Profile me, List<RoutineInfo> myRoutines, List<OtherMember> others) {
        Set<Long> myTemplates = myRoutines.stream().map(RoutineInfo::templateId).filter(Objects::nonNull).collect(Collectors.toSet());
        return others.stream()
                .filter(o -> o.profile() != null && !o.outcomes().isEmpty())
                .map(o -> new Neighbor(o, similarity(me, myTemplates, o)))
                .filter(nb -> nb.similarity() >= 0.5)
                .sorted(Comparator.comparingDouble(Neighbor::similarity).reversed())
                .limit(Math.max(1, settings.neighbors()))
                .toList();
    }

    static double similarity(Profile a, Set<Long> myTemplates, OtherMember other) {
        Profile b = other.profile();
        double goal = a.goal() == b.goal() ? 1 : related(a.goal(), b.goal()) ? 0.5 : 0;
        double level = 1 - Math.abs(a.level().ordinal() - b.level().ordinal()) / 2.0;
        double bmi = a.bmi() == null || b.bmi() == null ? 0.5 : Math.max(0, 1 - Math.abs(a.bmi() - b.bmi()) / 8.0);
        double days = 1 - Math.min(1, Math.abs(a.availableDays() - b.availableDays()) / 4.0);
        double age = a.age() == null || b.age() == null ? 0.5 : Math.max(0, 1 - Math.abs(a.age() - b.age()) / 20.0);
        double sex = a.sex() == null || b.sex() == null ? 0.5 : a.sex() == b.sex() ? 1 : 0;
        double profileSim = 0.32 * goal + 0.16 * level + 0.2 * bmi + 0.12 * days + 0.14 * age + 0.06 * sex;
        if (myTemplates.isEmpty()) return profileSim;
        Set<Long> theirs = other.outcomes().keySet();
        long common = theirs.stream().filter(myTemplates::contains).count();
        double jaccard = common / (double) (myTemplates.size() + theirs.size() - common);
        return 0.7 * profileSim + 0.3 * jaccard;
    }

    List<RoutineSuggestion> suggestRoutines(Profile profile, List<RoutineInfo> active, List<RoutineInfo> templates,
                                            List<Neighbor> neighbors, double alpha, int limit) {
        Set<Long> adopted = active.stream().map(RoutineInfo::templateId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Region, Integer> mySets = setsByRegion(active.stream().flatMap(r -> r.exercises().stream()).toList());
        Set<Long> myExercises = active.stream().flatMap(r -> r.exercises().stream()).map(p -> p.exercise().id()).collect(Collectors.toSet());
        ClientProfiler.Prescription rx = ClientProfiler.prescribe(profile);
        ClientProfiler profiler = new ClientProfiler(library);

        List<RoutineSuggestion> scored = new ArrayList<>();
        for (RoutineInfo t : templates) {
            if (adopted.contains(t.id()) || t.exercises().isEmpty()) continue;
            List<String> reasons = new ArrayList<>();
            List<String> warnings = new ArrayList<>();

            // --- Contenido ---
            double goal = t.goal() == profile.goal() ? 1 : related(t.goal(), profile.goal()) ? 0.5 : 0;
            if (goal == 1) reasons.add("Encaja con tu objetivo: " + profile.goal().getLabel().toLowerCase());

            int diff = t.level().ordinal() - profile.level().ordinal();
            double level = diff == 0 ? 1 : diff == -1 ? 0.6 : diff == 1 ? 0.3 : 0;
            if (diff == 0) reasons.add("Es de tu nivel");
            else if (diff > 0) warnings.add("Es de nivel " + t.level().getLabel().toLowerCase() + ", por encima del tuyo");

            double days;
            if (profile.availableDays() <= 0) days = 0.6;
            else if (t.daysPerWeek() <= profile.availableDays()) {
                days = 1;
                reasons.add(t.daysPerWeek() + " días a la semana (tienes " + profile.availableDays() + " disponibles)");
            } else {
                days = Math.max(0, 1 - (t.daysPerWeek() - profile.availableDays()) * 0.35);
                warnings.add("Pide " + t.daysPerWeek() + " días y tienes " + profile.availableDays());
            }

            double body = bodyFit(profile, t, reasons);

            Map<Region, Integer> tSets = setsByRegion(t.exercises());
            List<Region> newRegions = new ArrayList<>();
            double complement;
            if (active.isEmpty()) {
                complement = 0.7;
            } else {
                int total = Math.max(1, tSets.values().stream().mapToInt(Integer::intValue).sum());
                int novel = 0;
                for (var e : tSets.entrySet()) {
                    if (mySets.getOrDefault(e.getKey(), 0) < 3 && e.getValue() >= 3) {
                        novel += e.getValue();
                        if (e.getKey() != Region.CORE) newRegions.add(e.getKey());
                    }
                }
                Set<Long> tEx = t.exercises().stream().map(p -> p.exercise().id()).collect(Collectors.toSet());
                long common = tEx.stream().filter(myExercises::contains).count();
                double jaccard = common / (double) (tEx.size() + myExercises.size() - common);
                complement = 0.6 * (novel / (double) total) + 0.4 * (1 - jaccard);
                if (!newRegions.isEmpty()) {
                    reasons.add("Trabaja " + newRegions.stream().map(REGION_LABEL::get).collect(Collectors.joining(" y "))
                            + ", que ahora apenas entrenas");
                }
                if (jaccard > 0.5) warnings.add("Repite muchos ejercicios de tus rutinas");
            }

            // Tipo de cliente: cuanto menos haya que cambiar para adaptarla, mejor encaja
            ClientProfiler.AdaptedRoutine adapted = profiler.adapt(t, profile, rx);
            int size = t.exercises().size();
            double typeFit = Math.max(0, 1 - 0.6 * adapted.swapped() / (double) size - 0.8 * adapted.removed() / (double) size);
            if (adapted.swapped() == 0 && adapted.removed() == 0) {
                reasons.add("Encaja con tu perfil («" + rx.type().getLabel() + "») sin cambiar ejercicios");
            }
            if (adapted.estimatedMinutes() <= rx.sessionMinutes()) {
                reasons.add("Adaptada a ti dura unos " + adapted.estimatedMinutes() + " min");
            }

            double content = 0.26 * goal + 0.16 * level + 0.12 * days + 0.12 * body + 0.18 * complement + 0.16 * typeFit;

            long risky = t.exercises().stream().filter(p -> !intersect(p.exercise().zones(), profile.injuries()).isEmpty()).count();
            if (risky > 0) {
                content *= 1 - 0.8 * risky / (double) t.exercises().size();
                warnings.add(risky + (risky == 1 ? " ejercicio carga " : " ejercicios cargan ")
                        + zoneList(profile.injuries()) + " (se pueden cambiar después)");
            }

            // --- Colaborativa ---
            double weighted = 0, sims = 0, perWeek = 0, progress = 0;
            int used = 0;
            for (Neighbor nb : neighbors) {
                Outcome o = nb.member().outcomes().get(t.id());
                if (o == null || o.workouts() < settings.minWorkouts()) continue;
                double adherence = Math.min(1, o.workoutsPerWeek() / Math.max(1, t.daysPerWeek()));
                double gain = Math.max(0, Math.min(1, o.progression() / 0.15));
                weighted += nb.similarity() * (0.5 * adherence + 0.5 * gain);
                sims += nb.similarity();
                perWeek += o.workoutsPerWeek();
                progress += o.progression();
                used++;
            }
            Double collaborative = used >= 2 ? weighted / sims : null;
            if (collaborative != null) {
                reasons.add(String.format(Locale.forLanguageTag("es"),
                        "%d socios parecidos a ti la siguen: %.1f entrenos/semana y %+d %% de fuerza",
                        used, perWeek / used, Math.round(100 * progress / used)));
            }

            double a = collaborative == null ? 1 : alpha;
            double score = a * content + (1 - a) * (collaborative == null ? 0 : collaborative);
            scored.add(new RoutineSuggestion(t.id(), t.name(), t.goal(), t.level(), t.daysPerWeek(), score, content,
                    collaborative, used, reasons, warnings, newRegions, adapted));
        }

        scored.sort(Comparator.comparingDouble(RoutineSuggestion::score).reversed());
        // Diversidad: como mucho maxPerGoal rutinas con el mismo objetivo
        Map<Goal, Integer> perGoal = new EnumMap<>(Goal.class);
        List<RoutineSuggestion> out = new ArrayList<>();
        for (RoutineSuggestion s : scored) {
            if (out.size() >= limit) break;
            int count = perGoal.getOrDefault(s.goal(), 0);
            if (count >= Math.max(1, settings.maxPerGoal())) continue;
            perGoal.put(s.goal(), count + 1);
            out.add(s);
        }
        return out;
    }

    /** Encaje con el cuerpo del socio según su IMC. */
    private static double bodyFit(Profile profile, RoutineInfo t, List<String> reasons) {
        Double bmi = profile.bmi();
        if (bmi == null) return 0.6;
        double lowImpact = t.exercises().stream().filter(p -> p.exercise().impact() != Impact.ALTO).count()
                / (double) t.exercises().size();
        String imc = String.format(Locale.forLanguageTag("es"), "%.1f", bmi);
        if (bmi < 18.5) {
            if (t.goal() == Goal.GANAR_MUSCULO) {
                reasons.add("Con tu IMC (" + imc + ") te conviene ganar masa muscular");
                return 1;
            }
            return 0.4;
        }
        if (bmi < 25) return 0.8;
        boolean fits = t.goal() == Goal.PERDER_PESO || t.goal() == Goal.RESISTENCIA;
        if (bmi < 30) {
            if (fits) reasons.add("Con tu IMC (" + imc + ") ayuda a bajar grasa");
            return (fits ? 0.6 : 0.3) + 0.4 * lowImpact;
        }
        double fullyLow = t.exercises().stream().filter(p -> p.exercise().impact() == Impact.BAJO).count()
                / (double) t.exercises().size();
        if (fullyLow >= 0.7) reasons.add("Con tu IMC (" + imc + ") casi todo es de bajo impacto");
        return fullyLow * (fits ? 1 : 0.7);
    }

    // =====================================================================================
    // Utilidades
    // =====================================================================================

    static boolean related(Goal a, Goal b) {
        Set<Goal> cardio = EnumSet.of(Goal.PERDER_PESO, Goal.RESISTENCIA);
        Set<Goal> soft = EnumSet.of(Goal.FLEXIBILIDAD, Goal.BIENESTAR);
        return (cardio.contains(a) && cardio.contains(b)) || (soft.contains(a) && soft.contains(b));
    }

    static Map<Region, Integer> setsByRegion(List<PlannedExercise> exercises) {
        Map<Region, Integer> sets = new EnumMap<>(Region.class);
        for (PlannedExercise p : exercises) sets.merge(p.exercise().muscle().getRegion(), p.sets(), Integer::sum);
        return sets;
    }

    /** Alternativa del mismo grupo muscular que no cargue zonas lesionadas y no esté ya en la rutina. */
    private Optional<ExerciseInfo> alternative(ExerciseInfo ex, Profile profile, Set<Long> inRoutine, boolean preferLowImpact) {
        return library.stream()
                .filter(e -> e.id() != ex.id() && !inRoutine.contains(e.id()) && e.muscle() == ex.muscle())
                .filter(e -> intersect(e.zones(), profile.injuries()).isEmpty())
                .filter(e -> e.level().ordinal() <= profile.level().ordinal())
                .min(Comparator.comparingInt((ExerciseInfo e) -> preferLowImpact ? e.impact().ordinal() : 0)
                        .thenComparingInt(e -> e.mechanics() == ex.mechanics() ? 0 : 1)
                        .thenComparing(ExerciseInfo::name))
                .map(e -> reserve(inRoutine, e));
    }

    /** Variante para romper un estancamiento: mismo músculo, mismo tipo, otro material si puede ser. */
    private Optional<ExerciseInfo> variation(ExerciseInfo ex, Profile profile, Set<Long> inRoutine) {
        return library.stream()
                .filter(e -> e.id() != ex.id() && !inRoutine.contains(e.id()) && e.muscle() == ex.muscle())
                .filter(e -> e.mechanics() == ex.mechanics() && e.usesWeight())
                .filter(e -> intersect(e.zones(), profile.injuries()).isEmpty())
                .filter(e -> e.level().ordinal() <= profile.level().ordinal())
                .min(Comparator.comparingInt((ExerciseInfo e) -> e.equipment() == ex.equipment() ? 1 : 0)
                        .thenComparing(ExerciseInfo::name))
                .map(e -> reserve(inRoutine, e));
    }

    /** Marca la alternativa como usada para no proponerla dos veces en la misma rutina. */
    private static ExerciseInfo reserve(Set<Long> used, ExerciseInfo e) {
        used.add(e.id());
        return e;
    }

    /** Ejercicio para un grupo muscular: compuesto, de su nivel, sin lesiones ni repetidos. */
    private Optional<ExerciseInfo> pick(MuscleGroup muscle, Profile profile, Set<Long> used) {
        Double bmi = profile.bmi();
        return library.stream()
                .filter(e -> e.muscle() == muscle && !used.contains(e.id()))
                .filter(e -> intersect(e.zones(), profile.injuries()).isEmpty())
                .filter(e -> e.level().ordinal() <= profile.level().ordinal())
                .filter(e -> bmi == null || bmi < 30 || e.impact() != Impact.ALTO)
                .min(Comparator.comparingInt((ExerciseInfo e) -> e.mechanics() == Mechanics.COMPUESTO ? 0 : 1)
                        .thenComparing(ExerciseInfo::name))
                .map(e -> reserve(used, e));
    }

    private static Adjustment swap(RoutineInfo routine, PlannedExercise planned, ExerciseInfo alt, int priority,
                                   String why, String how) {
        return new Adjustment(key(Kind.CAMBIAR_EJERCICIO, planned.routineExerciseId(), alt.id()), Kind.CAMBIAR_EJERCICIO,
                routine.id(), routine.name(), planned.routineExerciseId(), planned.exercise().id(), planned.exercise().name(),
                "Cambia " + planned.exercise().name() + " por " + alt.name(), List.of(why, how),
                new Change(null, alt.id(), alt.name(), null, null, null), priority);
    }

    private static Adjustment add(RoutineInfo routine, ExerciseInfo ex, Profile profile, int priority, String why, String how) {
        int[] range = ex.muscle() == MuscleGroup.CARDIO ? new int[] { 10, 20 } : repRange(profile.goal());
        int sets = ex.muscle() == MuscleGroup.CARDIO ? 1 : 3;
        return new Adjustment("ANADIR_EJERCICIO:r" + routine.id() + ":" + ex.id(), Kind.ANADIR_EJERCICIO, routine.id(),
                routine.name(), null, ex.id(), ex.name(), "Añade " + ex.name() + " a «" + routine.name() + "»",
                List.of(why, how), new Change(null, ex.id(), ex.name(), range[0], range[1], sets), priority);
    }

    static String key(Kind kind, long routineExerciseId, double value) {
        return kind.name() + ":re" + routineExerciseId + ":" + fmt(value);
    }

    private static boolean allAtLeast(List<SetLog> sets, int reps) {
        return !sets.isEmpty() && sets.stream().allMatch(s -> s.reps() >= reps);
    }

    private static boolean mostlyBelow(List<SetLog> sets, int reps) {
        long below = sets.stream().filter(s -> s.reps() < reps).count();
        return !sets.isEmpty() && below * 2 > sets.size();
    }

    private static double bestOneRm(List<List<SetLog>> sessions) {
        return sessions.stream().flatMap(List::stream).mapToDouble(SetLog::oneRepMax).max().orElse(0);
    }

    static double roundTo(double value, double step) {
        return Math.round(value / step) * step;
    }

    static String fmt(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value).replace('.', ',');
    }

    private static Set<BodyZone> intersect(Set<BodyZone> a, Set<BodyZone> b) {
        if (a.isEmpty() || b.isEmpty()) return Set.of();
        EnumSet<BodyZone> out = EnumSet.copyOf(a);
        out.retainAll(b);
        return out;
    }

    private static String zoneList(Set<BodyZone> zones) {
        List<String> names = zones.stream().map(BodyZone::getLabel).toList();
        if (names.size() <= 1) return names.isEmpty() ? "" : names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + " y " + names.get(names.size() - 1);
    }
}
