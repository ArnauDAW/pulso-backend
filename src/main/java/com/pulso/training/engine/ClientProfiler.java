package com.pulso.training.engine;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.Experience;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;
import com.pulso.training.Mechanics;
import com.pulso.training.MuscleGroup;
import com.pulso.training.engine.RoutineModel.*;

import java.util.*;

/**
 * Tipo de cliente y adaptación de rutinas. No todos los socios deben hacer la misma rutina igual:
 * con la encuesta inicial (edad, peso, altura, experiencia, objetivo, minutos por sesión y lesiones)
 * se decide un <b>tipo de cliente</b> y su <b>pauta</b> (series, repeticiones, descanso, impacto y
 * nivel máximos). Después cada plantilla del gimnasio se adapta a esa pauta:
 * <ol>
 *   <li>Se cambian los ejercicios que cargan una zona lesionada, tienen más impacto del permitido o
 *       son de un nivel superior, por otros del mismo músculo que sí encajan.</li>
 *   <li>Series, repeticiones y descanso pasan a los de la pauta.</li>
 *   <li>Si no cabe en los minutos que tiene, se quitan series de aislamiento y después ejercicios
 *       de aislamiento (los multiarticulares se quedan).</li>
 * </ol>
 * El orden de los tipos es de más a menos prioritario: la salud manda sobre el objetivo.
 */
public final class ClientProfiler {

    /** Minutos de calentamiento que se suman a cada sesión. */
    static final int WARM_UP_MIN = 5;
    /** Segundos de trabajo de una serie de fuerza. */
    static final int SET_WORK_SEC = 45;
    /** Minutos por sesión si el socio no los ha dicho. */
    static final int DEFAULT_SESSION_MIN = 60;

    public enum ClientType {
        MAYOR("Salud y movilidad (+60)",
                "Fuerza para el día a día con poco impacto, movimientos controlados y descansos largos."),
        CONTROL_PESO("Control de peso",
                "Bajo impacto para cuidar las articulaciones, más repeticiones y descansos cortos para gastar más."),
        JOVEN("Joven en formación",
                "Técnica antes que peso: rangos de repeticiones medios y nada de máximos."),
        INICIACION("Iniciación",
                "Aprender los movimientos básicos con poco volumen y cargas que dejen margen."),
        MUSCULO("Ganar músculo",
                "Más series por músculo, 6–12 repeticiones cerca del fallo y descansos completos."),
        QUEMAR_GRASA("Quemar grasa",
                "Circuitos con descansos cortos, repeticiones altas y algo de cardio."),
        RESISTENCIA("Resistencia",
                "Muchas repeticiones con poco descanso para aguantar más."),
        BIENESTAR("Bienestar y movilidad",
                "Entrenar sin machacarse: volumen moderado, impacto medio y mucha técnica.");

        private final String label;
        private final String description;

        ClientType(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public String getLabel() { return label; }
        public String getDescription() { return description; }
    }

    /** Pauta de entrenamiento de un tipo de cliente. */
    public record Prescription(ClientType type, int maxSets, int repsMin, int repsMax, int restSeconds,
                               Impact maxImpact, Level maxLevel, int sessionMinutes, List<String> why,
                               List<String> tips) {
    }

    /** cardio: repsMin/repsMax son minutos. */
    public record AdaptedExercise(long exerciseId, String name, int sets, int repsMin, int repsMax, int restSeconds,
                                  Long replacedId, String replacedName, boolean cardio) {
    }

    /** Plantilla ya adaptada al socio, con la lista de cambios en lenguaje llano. */
    public record AdaptedRoutine(List<AdaptedExercise> exercises, int estimatedMinutes, int swapped, int removed,
                                 List<String> changes) {
    }

    private final List<ExerciseInfo> library;

    public ClientProfiler(List<ExerciseInfo> library) {
        this.library = List.copyOf(library);
    }

    // =====================================================================================
    // Tipo de cliente
    // =====================================================================================

    /** Clasifica al socio y devuelve su pauta. */
    public static Prescription prescribe(Profile p) {
        Integer age = p.age();
        Double bmi = p.bmi();
        boolean novice = p.level() == Level.PRINCIPIANTE
                || p.experience() == Experience.NUNCA || p.experience() == Experience.MENOS_6_MESES;
        int minutes = p.sessionMinutes() == null ? DEFAULT_SESSION_MIN : p.sessionMinutes();
        List<String> why = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        String imc = bmi == null ? null : String.format(Locale.forLanguageTag("es"), "%.1f", bmi);

        if (age != null && age >= 60) {
            why.add("Tienes " + age + " años");
            tips.add("Calienta al menos 10 minutos y termina estirando.");
            tips.add("Mejor máquinas y poleas: guían el movimiento y protegen las articulaciones.");
            tips.add("Deja siempre 2 o 3 repeticiones en la recámara: nada de llegar al fallo.");
            boolean muscle = p.goal() == Goal.GANAR_MUSCULO;
            return new Prescription(ClientType.MAYOR, 3, muscle ? 10 : 12, muscle ? 12 : 15, 90, Impact.BAJO,
                    novice ? Level.PRINCIPIANTE : Level.INTERMEDIO, minutes, why, tips);
        }
        if (bmi != null && bmi >= 30) {
            why.add("Tu IMC es " + imc + " (" + RoutineRecommender.bmiLabel(bmi).toLowerCase() + ")");
            tips.add("Sin saltos ni carrera de momento: bici, elíptica o remo cuidan rodillas y tobillos.");
            tips.add("Lo que más ayuda es la constancia: mejor 3 días todas las semanas que 5 una sola.");
            tips.add("Acompaña el entreno con dieta: sin ella cuesta mucho perder peso.");
            return new Prescription(ClientType.CONTROL_PESO, 3, 12, 15, 60, Impact.BAJO, maxLevel(p.level(), novice),
                    minutes, why, tips);
        }
        if (age != null && age < 18) {
            why.add("Tienes " + age + " años");
            tips.add("Aprende bien la técnica con poco peso antes de subir.");
            tips.add("No hagas máximos ni series al fallo con cargas altas.");
            tips.add("Duerme bien y come suficiente: estás creciendo.");
            return new Prescription(ClientType.JOVEN, 3, 10, 15, 90, Impact.MEDIO, Level.INTERMEDIO, minutes, why, tips);
        }
        if (novice) {
            why.add(p.experience() != null ? p.experience().getLabel() : "Nivel principiante");
            tips.add("Las primeras 2–4 semanas, pesos con los que hagas todas las repeticiones con buena técnica.");
            tips.add("Pide a un monitor que te enseñe los ejercicios con barra.");
            tips.add("Sube el peso cuando hagas el tope de repeticiones en todas las series (PULSO te avisará).");
            int[] r = p.goal() == Goal.RESISTENCIA ? new int[] { 12, 15 } : new int[] { 10, 12 };
            return new Prescription(ClientType.INICIACION, 3, r[0], r[1], 90, Impact.MEDIO, Level.PRINCIPIANTE,
                    minutes, why, tips);
        }
        why.add("Tu objetivo: " + p.goal().getLabel().toLowerCase());
        return switch (p.goal()) {
            case GANAR_MUSCULO -> {
                boolean advanced = p.level() == Level.AVANZADO;
                tips.add("Las últimas repeticiones de cada serie deben costar de verdad.");
                tips.add("Come suficiente proteína (unos 1,6–2 g por kilo de peso).");
                yield new Prescription(ClientType.MUSCULO, 4, advanced ? 6 : 8, advanced ? 10 : 12,
                        advanced ? 120 : 90, Impact.ALTO, Level.AVANZADO, minutes, why, tips);
            }
            case PERDER_PESO -> {
                tips.add("Descansa poco entre series para mantener las pulsaciones altas.");
                tips.add("Añade 10–15 minutos de cardio al final si te queda tiempo.");
                yield new Prescription(ClientType.QUEMAR_GRASA, 3, 12, 15, 45,
                        bmi != null && bmi >= 25 ? Impact.MEDIO : Impact.ALTO, Level.AVANZADO, minutes, why, tips);
            }
            case RESISTENCIA -> {
                tips.add("Aguanta el ritmo: mejor menos peso que alargar los descansos.");
                yield new Prescription(ClientType.RESISTENCIA, 3, 15, 20, 45, Impact.ALTO, Level.AVANZADO,
                        minutes, why, tips);
            }
            case FLEXIBILIDAD, BIENESTAR -> {
                tips.add("Haz todo el recorrido de cada ejercicio, despacio y controlado.");
                tips.add("Termina con 5–10 minutos de estiramientos.");
                yield new Prescription(ClientType.BIENESTAR, 3, 12, 15, 60, Impact.MEDIO, Level.INTERMEDIO,
                        minutes, why, tips);
            }
        };
    }

    private static Level maxLevel(Level level, boolean novice) {
        return novice ? Level.PRINCIPIANTE : level;
    }

    // =====================================================================================
    // Adaptar una plantilla
    // =====================================================================================

    public AdaptedRoutine adapt(RoutineInfo template, Profile profile, Prescription rx) {
        List<String> changes = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        template.exercises().forEach(p -> used.add(p.exercise().id()));
        List<Item> items = new ArrayList<>();
        int swapped = 0, removed = 0;

        for (PlannedExercise p : template.exercises()) {
            ExerciseInfo ex = p.exercise();
            String problem = problem(ex, profile, rx);
            ExerciseInfo chosen = ex;
            if (problem != null) {
                Optional<ExerciseInfo> alt = replacement(ex, profile, rx, used);
                if (alt.isPresent()) {
                    chosen = alt.get();
                    used.add(chosen.id());
                    swapped++;
                    changes.add(ex.name() + " → " + chosen.name() + " (" + problem + ")");
                } else if (!intersect(ex.zones(), profile.injuries()).isEmpty()
                        || ex.impact().ordinal() > rx.maxImpact().ordinal()) {
                    // Lesión o impacto: mejor quitarlo. Si solo es de un nivel superior, se queda
                    removed++;
                    changes.add("Sin " + ex.name() + ": " + problem + " y no hay otro parecido");
                    continue;
                }
            }
            boolean cardio = chosen.muscle() == MuscleGroup.CARDIO;
            int sets = cardio ? p.sets() : Math.max(1, Math.min(p.sets(), rx.maxSets()));
            int repsMin = cardio ? p.repsMin() : rx.repsMin();
            int repsMax = cardio ? p.repsMax() : rx.repsMax();
            int rest = cardio ? 60 : chosen.mechanics() == Mechanics.AISLAMIENTO ? Math.max(45, rx.restSeconds() - 30)
                    : rx.restSeconds();
            items.add(new Item(chosen, sets, repsMin, repsMax, rest, chosen == ex ? null : ex));
        }

        // Que quepa en los minutos que tiene: primero menos series de aislamiento, luego quitar aislamiento
        int limit = rx.sessionMinutes();
        int before = minutes(items);
        if (before > limit) {
            for (int i = items.size() - 1; i >= 0 && minutes(items) > limit; i--) {
                Item it = items.get(i);
                if (it.exercise.mechanics() == Mechanics.AISLAMIENTO && it.sets > 2) it.sets = 2;
            }
            for (int i = items.size() - 1; i >= 0 && minutes(items) > limit && items.size() > 3; i--) {
                Item it = items.get(i);
                if (it.exercise.mechanics() == Mechanics.AISLAMIENTO && it.exercise.muscle() != MuscleGroup.CARDIO) {
                    items.remove(i);
                    removed++;
                    changes.add("Sin " + it.exercise.name() + " para que quepa en " + limit + " min");
                }
            }
            // Si aún no cabe, una serie menos en todo (nunca menos de 2)
            boolean fewer = false;
            while (minutes(items) > limit && items.stream().anyMatch(it -> it.sets > 2 && it.exercise.muscle() != MuscleGroup.CARDIO)) {
                for (Item it : items) {
                    if (it.sets > 2 && it.exercise.muscle() != MuscleGroup.CARDIO) it.sets--;
                }
                fewer = true;
            }
            if (fewer) changes.add("Una serie menos por ejercicio para que quepa en " + limit + " min");
            else if (minutes(items) < before && changes.stream().noneMatch(c -> c.contains("para que quepa"))) {
                changes.add("Menos series de aislamiento para que quepa en " + limit + " min");
            }
        }

        changes.add(0, rx.maxSets() + " series como mucho, " + rx.repsMin() + "–" + rx.repsMax()
                + " repeticiones y " + rx.restSeconds() + " s de descanso");
        List<AdaptedExercise> out = items.stream().map(it -> new AdaptedExercise(it.exercise.id(), it.exercise.name(),
                it.sets, it.repsMin, it.repsMax, it.rest, it.replaced == null ? null : it.replaced.id(),
                it.replaced == null ? null : it.replaced.name(), it.exercise.muscle() == MuscleGroup.CARDIO)).toList();
        return new AdaptedRoutine(out, minutes(items), swapped, removed, changes);
    }

    /** Por qué un ejercicio no encaja con el socio, o null si encaja. */
    static String problem(ExerciseInfo ex, Profile profile, Prescription rx) {
        Set<BodyZone> hurt = intersect(ex.zones(), profile.injuries());
        if (!hurt.isEmpty()) return "carga " + hurt.iterator().next().getLabel().toLowerCase();
        if (ex.impact().ordinal() > rx.maxImpact().ordinal()) return "impacto " + ex.impact().name().toLowerCase();
        if (ex.level().ordinal() > rx.maxLevel().ordinal()) return "es de nivel " + ex.level().getLabel().toLowerCase();
        return null;
    }

    private Optional<ExerciseInfo> replacement(ExerciseInfo ex, Profile profile, Prescription rx, Set<Long> used) {
        return library.stream()
                .filter(e -> e.id() != ex.id() && !used.contains(e.id()) && e.muscle() == ex.muscle())
                .filter(e -> problem(e, profile, rx) == null)
                .min(Comparator.comparingInt((ExerciseInfo e) -> e.mechanics() == ex.mechanics() ? 0 : 1)
                        .thenComparingInt(e -> e.impact().ordinal())
                        .thenComparing(ExerciseInfo::name));
    }

    /** Duración estimada: calentamiento + (trabajo + descanso) de cada serie; el cardio son sus minutos. */
    static int minutes(List<Item> items) {
        double sec = WARM_UP_MIN * 60.0;
        for (Item it : items) {
            if (it.exercise.muscle() == MuscleGroup.CARDIO) sec += it.sets * it.repsMax * 60.0;
            else sec += it.sets * (SET_WORK_SEC + it.rest);
        }
        return (int) Math.round(sec / 60);
    }

    static final class Item {
        final ExerciseInfo exercise;
        int sets;
        final int repsMin;
        final int repsMax;
        final int rest;
        final ExerciseInfo replaced;

        Item(ExerciseInfo exercise, int sets, int repsMin, int repsMax, int rest, ExerciseInfo replaced) {
            this.exercise = exercise;
            this.sets = sets;
            this.repsMin = repsMin;
            this.repsMax = repsMax;
            this.rest = rest;
            this.replaced = replaced;
        }
    }

    private static Set<BodyZone> intersect(Set<BodyZone> a, Set<BodyZone> b) {
        if (a.isEmpty() || b.isEmpty()) return Set.of();
        EnumSet<BodyZone> out = EnumSet.copyOf(a);
        out.retainAll(b);
        return out;
    }
}
