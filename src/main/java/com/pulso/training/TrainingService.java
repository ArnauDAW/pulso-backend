package com.pulso.training;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.recommendation.SportProfileRepository;
import com.pulso.training.TrainingDtos.*;
import com.pulso.training.engine.ClientProfiler;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Rutinas (propias y plantillas del gimnasio) y registro de entrenos. */
@Service
public class TrainingService {

    private final ExerciseRepository exercises;
    private final RoutineRepository routines;
    private final WorkoutRepository workouts;
    private final UserRepository users;
    private final ActivityEventService activity;
    private final SportProfileRepository profiles;

    public TrainingService(ExerciseRepository exercises, RoutineRepository routines, WorkoutRepository workouts,
                           UserRepository users, ActivityEventService activity, SportProfileRepository profiles) {
        this.exercises = exercises;
        this.routines = routines;
        this.workouts = workouts;
        this.users = users;
        this.activity = activity;
        this.profiles = profiles;
    }

    // ===================== Ejercicios =====================

    @Transactional(readOnly = true)
    public List<ExerciseDto> exercises() {
        return exercises.findAllByOrderByMuscleGroupAscNameAsc().stream().map(ExerciseDto::from).toList();
    }

    // ===================== Rutinas =====================

    @Transactional(readOnly = true)
    public List<RoutineDto> myRoutines(Long userId) {
        List<Workout> history = workouts.findByUser_IdOrderByStartedAtDesc(userId);
        Map<Long, List<Workout>> byRoutine = history.stream().filter(w -> w.getRoutine() != null)
                .collect(Collectors.groupingBy(w -> w.getRoutine().getId()));
        return routines.findByUser_IdOrderByActiveDescUpdatedAtDesc(userId).stream()
                .map(r -> {
                    List<Workout> done = byRoutine.getOrDefault(r.getId(), List.of());
                    return RoutineDto.from(r, done.size(), done.isEmpty() ? null : done.get(0).getStartedAt(), 0);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RoutineDto> templates() {
        Map<Long, Long> members = routines.findByUserIsNotNullAndTemplateIsNotNull().stream()
                .collect(Collectors.groupingBy(r -> r.getTemplate().getId(), Collectors.counting()));
        return routines.findByUserIsNullOrderByNameAsc().stream()
                .map(r -> RoutineDto.from(r, 0, null, members.getOrDefault(r.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoutineDto routine(Long routineId, Long userId, boolean admin) {
        Routine r = load(routineId);
        if (!r.isTemplate() && !admin && !r.getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Esta rutina no es tuya");
        }
        return RoutineDto.from(r, 0, null, 0);
    }

    @Transactional
    public RoutineDto create(Long userId, RoutineRequest request) {
        User user = userId == null ? null : user(userId);
        Routine r = new Routine();
        r.setUser(user);
        fill(r, request);
        Routine saved = routines.save(r);
        if (user != null) {
            activity.record("ROUTINE_CREATED", user.getName() + " ha creado la rutina «" + saved.getName() + "»", null, user);
        }
        return RoutineDto.from(saved, 0, null, 0);
    }

    @Transactional
    public RoutineDto update(Long routineId, Long userId, boolean templateAdmin, RoutineRequest request) {
        Routine r = owned(routineId, userId, templateAdmin);
        fill(r, request);
        return RoutineDto.from(routines.save(r), 0, null, 0);
    }

    @Transactional
    public RoutineDto setActive(Long routineId, Long userId, boolean active) {
        Routine r = owned(routineId, userId, false);
        r.setActive(active);
        return RoutineDto.from(routines.save(r), 0, null, 0);
    }

    @Transactional
    public void delete(Long routineId, Long userId, boolean templateAdmin) {
        routines.delete(owned(routineId, userId, templateAdmin));
    }

    /** Copia una plantilla del gimnasio en las rutinas del socio. */
    @Transactional
    public RoutineDto copyTemplate(Long templateId, Long userId, ClientProfiler.AdaptedRoutine adapted) {
        return copyTemplate(templateId, userId, adapted, false);
    }

    /** Igual, pero byGym=true si se la asigna el gimnasio desde el panel (cambian los textos). */
    @Transactional
    public RoutineDto copyTemplate(Long templateId, Long userId, ClientProfiler.AdaptedRoutine adapted, boolean byGym) {
        Routine template = load(templateId);
        if (!template.isTemplate()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se pueden copiar plantillas del gimnasio");
        }
        User user = user(userId);
        boolean already = routines.findByUser_IdOrderByActiveDescUpdatedAtDesc(userId).stream()
                .anyMatch(r -> r.getTemplate() != null && r.getTemplate().getId().equals(templateId) && r.isActive());
        if (already) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    byGym ? "Este socio ya tiene esta rutina activa" : "Ya tienes esta rutina activa");
        }
        Routine copy = new Routine();
        copy.setUser(user);
        copy.setTemplate(template);
        copy.setName(template.getName());
        copy.setDescription(template.getDescription());
        copy.setGoal(template.getGoal());
        copy.setLevel(template.getLevel());
        copy.setDaysPerWeek(template.getDaysPerWeek());
        if (adapted != null && !adapted.exercises().isEmpty()) {
            // Adaptada al tipo de cliente: otros ejercicios, series, repeticiones y descanso
            Map<Long, RoutineExercise> original = new HashMap<>();
            template.getExercises().forEach(i -> original.put(i.getExercise().getId(), i));
            for (ClientProfiler.AdaptedExercise x : adapted.exercises()) {
                RoutineExercise same = original.get(x.exerciseId());
                Exercise ex = same != null ? same.getExercise() : exercises.findById(x.exerciseId())
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ejercicio no encontrado"));
                copy.addExercise(ex, x.sets(), x.repsMin(), x.repsMax(), x.restSeconds(),
                        same == null ? null : same.getTargetWeightKg());
            }
            copy.setDescription(adaptedNote(template.getDescription(), adapted));
        } else {
            for (RoutineExercise item : template.getExercises()) {
                copy.addExercise(item.getExercise(), item.getSets(), item.getRepsMin(), item.getRepsMax(),
                        item.getRestSeconds(), item.getTargetWeightKg());
            }
        }
        Routine saved = routines.save(copy);
        activity.record("ROUTINE_FROM_TEMPLATE", byGym
                ? "El gimnasio ha asignado a " + user.getName() + " la rutina «" + template.getName() + "»"
                : user.getName() + " ha añadido la rutina del gimnasio «" + template.getName() + "»", null, user);
        return RoutineDto.from(saved, 0, null, 0);
    }

    private void fill(Routine r, RoutineRequest request) {
        r.setName(request.name().trim());
        r.setDescription(request.description() == null || request.description().isBlank() ? null : request.description().trim());
        r.setGoal(request.goal());
        r.setLevel(request.level());
        r.setDaysPerWeek(request.daysPerWeek());
        Map<Long, Exercise> byId = exercises.findAllById(
                request.exercises().stream().map(RoutineExerciseRequest::exerciseId).toList()).stream()
                .collect(Collectors.toMap(Exercise::getId, Function.identity()));
        r.getExercises().clear();
        for (RoutineExerciseRequest item : request.exercises()) {
            Exercise exercise = byId.get(item.exerciseId());
            if (exercise == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hay un ejercicio que no existe");
            }
            if (item.repsMin() > item.repsMax()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "En " + exercise.getName() + " el mínimo de repeticiones supera al máximo");
            }
            r.addExercise(exercise, item.sets(), item.repsMin(), item.repsMax(),
                    item.restSeconds() == null ? 90 : item.restSeconds(), item.targetWeightKg());
        }
    }

    Routine load(Long routineId) {
        return routines.findWithExercisesById(routineId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado la rutina"));
    }

    /** La rutina es del socio (o, con templateAdmin, una plantilla que edita el admin). */
    Routine owned(Long routineId, Long userId, boolean templateAdmin) {
        Routine r = load(routineId);
        if (templateAdmin ? !r.isTemplate() : (r.isTemplate() || !r.getUser().getId().equals(userId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes modificar esta rutina");
        }
        return r;
    }

    // ===================== Entrenos =====================

    @Transactional
    public WorkoutDto logWorkout(Long userId, WorkoutRequest request) {
        User user = user(userId);
        Routine routine = null;
        if (request.routineId() != null) {
            routine = owned(request.routineId(), userId, false);
        }
        LocalDateTime finished = request.finishedAt() == null ? LocalDateTime.now() : request.finishedAt();
        if (finished.isBefore(request.startedAt())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El entreno no puede acabar antes de empezar");
        }
        if (request.startedAt().isAfter(LocalDateTime.now().plusMinutes(5))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pueden registrar entrenos futuros");
        }

        // Mejor 1RM previo de cada ejercicio, para detectar récords
        Map<Long, Double> previousBest = bestOneRepMax(workouts.findByUser_IdOrderByStartedAtDesc(userId));

        Workout w = new Workout();
        w.setUser(user);
        w.setRoutine(routine);
        String name = request.name() == null || request.name().isBlank()
                ? (routine != null ? routine.getName() : "Entreno libre") : request.name().trim();
        w.setName(name);
        w.setStartedAt(request.startedAt());
        w.setFinishedAt(finished);
        w.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        Map<Long, Exercise> byId = exercises.findAllById(
                request.sets().stream().map(WorkoutSetRequest::exerciseId).distinct().toList()).stream()
                .collect(Collectors.toMap(Exercise::getId, Function.identity()));
        for (WorkoutSetRequest s : request.sets()) {
            Exercise exercise = byId.get(s.exerciseId());
            if (exercise == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hay un ejercicio que no existe");
            }
            w.addSet(exercise, s.setNumber(), s.weightKg().setScale(2, RoundingMode.HALF_UP), s.reps());
        }
        Workout saved = workouts.save(w);

        List<String> records = new ArrayList<>();
        bestOneRepMax(List.of(saved)).forEach((exerciseId, best) -> {
            Double before = previousBest.get(exerciseId);
            if (before != null && best > before + 0.01 && TrainingDtos.weighted(byId.get(exerciseId))) {
                records.add(byId.get(exerciseId).getName());
            }
        });
        activity.record("WORKOUT_LOGGED", user.getName() + " ha registrado el entreno «" + name + "» ("
                + saved.getSets().size() + " series" + (records.isEmpty() ? "" : ", " + records.size() + " récords") + ")",
                null, user);
        return toDto(saved, records);
    }

    @Transactional(readOnly = true)
    public List<WorkoutDto> history(Long userId, int limit) {
        return workouts.findByUser_IdOrderByStartedAtDesc(userId, PageRequest.of(0, limit)).stream()
                .map(w -> toDto(w, List.of()))
                .toList();
    }

    @Transactional
    public void deleteWorkout(Long workoutId, Long userId) {
        Workout w = workouts.findById(workoutId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado el entreno"));
        if (!w.getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este entreno no es tuyo");
        }
        workouts.delete(w);
    }

    /** Series de la última vez que hizo cada ejercicio (para rellenar el entreno). */
    @Transactional(readOnly = true)
    public List<LastSetsDto> lastSets(Long userId) {
        Map<Long, LastSetsDto> last = new LinkedHashMap<>();
        List<Workout> all = workouts.findByUser_IdOrderByStartedAtDesc(userId);
        Map<Long, Double> best = bestOneRepMax(all);
        for (Workout w : all) {
            Map<Long, List<WorkoutSet>> byExercise = w.getSets().stream()
                    .collect(Collectors.groupingBy(s -> s.getExercise().getId(), LinkedHashMap::new, Collectors.toList()));
            byExercise.forEach((exerciseId, sets) -> last.computeIfAbsent(exerciseId, id -> new LastSetsDto(id,
                    w.getStartedAt(),
                    sets.stream().sorted(Comparator.comparingInt(WorkoutSet::getSetNumber))
                            .map(s -> new SetDto(s.getSetNumber(), s.getWeightKg(), s.getReps())).toList(),
                    round1(best.getOrDefault(id, 0.0)))));
        }
        return List.copyOf(last.values());
    }

    /**
     * Progreso de un ejercicio: por cada entreno en que se hizo, el mejor 1RM estimado, la mejor
     * serie y el volumen. Es la gráfica que se abre al pulsar un récord en el historial.
     */
    @Transactional(readOnly = true)
    public List<ProgressPointDto> progress(Long userId, Long exerciseId) {
        List<ProgressPointDto> points = new ArrayList<>();
        List<Workout> all = workouts.findByUser_IdOrderByStartedAtDesc(userId);
        for (int i = all.size() - 1; i >= 0; i--) {
            Workout w = all.get(i);
            double best = 0;
            double volume = 0;
            int sets = 0;
            WorkoutSet top = null;
            for (WorkoutSet s : w.getSets()) {
                if (!s.getExercise().getId().equals(exerciseId) || s.getReps() <= 0) continue;
                sets++;
                volume += s.getWeightKg() == null ? 0 : s.getWeightKg().doubleValue() * s.getReps();
                double rm = s.estimatedOneRepMax();
                if (top == null || rm > best) {
                    best = rm;
                    top = s;
                }
            }
            if (top != null) {
                points.add(new ProgressPointDto(w.getStartedAt(), round1(best), top.getWeightKg(), top.getReps(),
                        round1(volume), sets));
            }
        }
        return points;
    }

    /** Resumen por ejercicio de todo lo que ha entrenado el socio (solo los ejercicios que ha hecho). */
    @Transactional(readOnly = true)
    public List<ExerciseHistoryDto> exerciseHistory(Long userId) {
        Map<Long, ExerciseAcc> acc = new HashMap<>();
        for (Workout w : workouts.findByUser_IdOrderByStartedAtDesc(userId)) {
            for (WorkoutSet s : w.getSets()) {
                ExerciseAcc a = acc.computeIfAbsent(s.getExercise().getId(), k -> new ExerciseAcc());
                a.workouts.add(w.getId());
                a.sets++;
                a.maxReps = Math.max(a.maxReps, s.getReps());
                if (a.last == null || w.getStartedAt().isAfter(a.last)) a.last = w.getStartedAt();
                if (TrainingDtos.weighted(s.getExercise()) && s.getReps() > 0
                        && (a.best == null || s.estimatedOneRepMax() > a.best.estimatedOneRepMax())) {
                    a.best = s;
                }
            }
        }
        return acc.entrySet().stream().map(e -> {
            ExerciseAcc a = e.getValue();
            WorkoutSet b = a.best;
            return new ExerciseHistoryDto(e.getKey(), a.workouts.size(), a.sets,
                    b == null ? null : round1(b.estimatedOneRepMax()), b == null ? null : b.getWeightKg(),
                    b == null ? null : b.getReps(), a.maxReps, a.last);
        }).sorted(Comparator.comparing(ExerciseHistoryDto::lastDate).reversed()).toList();
    }

    /** Acumulador de {@link #exerciseHistory}. */
    private static final class ExerciseAcc {
        final Set<Long> workouts = new HashSet<>();
        int sets;
        int maxReps;
        LocalDateTime last;
        WorkoutSet best;
    }

    /**
     * Registro de una semana (de lunes a domingo). weekStart puede ser cualquier día: se usa su lunes.
     * Sin fecha, la semana actual.
     */
    @Transactional(readOnly = true)
    public WeekSummaryDto week(Long userId, LocalDate anyDay) {
        LocalDate today = LocalDate.now();
        LocalDate monday = (anyDay == null ? today : anyDay).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDateTime from = monday.atStartOfDay();
        LocalDateTime to = monday.plusWeeks(1).atStartOfDay();

        List<Workout> all = workouts.findByUser_IdOrderByStartedAtDesc(userId);
        List<Workout> thisWeek = all.stream()
                .filter(w -> !w.getStartedAt().isBefore(from) && w.getStartedAt().isBefore(to))
                .sorted(Comparator.comparing(Workout::getStartedAt)).toList();
        List<Workout> lastWeek = all.stream()
                .filter(w -> !w.getStartedAt().isBefore(from.minusWeeks(1)) && w.getStartedAt().isBefore(from)).toList();

        List<DayDto> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate d = monday.plusDays(i);
            List<Workout> list = thisWeek.stream().filter(w -> w.getStartedAt().toLocalDate().equals(d)).toList();
            days.add(new DayDto(d, list.size(), list.stream().mapToInt(w -> w.getSets().size()).sum(),
                    round1(list.stream().mapToDouble(TrainingService::volume).sum()),
                    list.stream().mapToLong(TrainingService::minutes).sum(),
                    list.stream().map(Workout::getName).toList()));
        }

        // Récords de la semana: ejercicios cuyo mejor 1RM supera todo lo anterior a este lunes
        Map<Long, Double> before = bestOneRepMax(all.stream().filter(w -> w.getStartedAt().isBefore(from)).toList());
        Map<Long, Double> during = bestOneRepMax(thisWeek);
        Map<Long, Exercise> used = new HashMap<>();
        thisWeek.forEach(w -> w.getSets().forEach(s -> used.put(s.getExercise().getId(), s.getExercise())));
        List<String> records = during.entrySet().stream()
                .filter(e -> TrainingDtos.weighted(used.get(e.getKey())))
                .filter(e -> before.containsKey(e.getKey()) && e.getValue() > before.get(e.getKey()) + 0.05)
                .map(e -> used.get(e.getKey()).getName()).sorted().toList();

        Integer goal = profiles.findByUser_Id(userId)
                .map(p -> p.getAvailableDays() == null || p.getAvailableDays().isEmpty() ? null : p.getAvailableDays().size())
                .orElse(null);

        return new WeekSummaryDto(monday, !today.isBefore(monday) && today.isBefore(monday.plusWeeks(1)), days,
                totals(thisWeek), totals(lastWeek), muscleLoad(thisWeek), records, goal,
                thisWeek.stream().map(w -> toDto(w, List.of())).toList());
    }

    private static WeekTotalsDto totals(List<Workout> list) {
        return new WeekTotalsDto(list.size(), list.stream().mapToInt(w -> w.getSets().size()).sum(),
                round1(list.stream().mapToDouble(TrainingService::volume).sum()),
                list.stream().mapToLong(TrainingService::minutes).sum());
    }

    private static long minutes(Workout w) {
        return w.getFinishedAt() == null ? 0 : Duration.between(w.getStartedAt(), w.getFinishedAt()).toMinutes();
    }

    /** Series por grupo muscular: 1 por serie si es el principal, 0,5 si es secundario. */
    static List<MuscleLoadDto> muscleLoad(Collection<Workout> list) {
        Map<MuscleGroup, Double> load = new EnumMap<>(MuscleGroup.class);
        for (Workout w : list) {
            for (WorkoutSet s : w.getSets()) {
                load.merge(s.getExercise().getMuscleGroup(), 1.0, Double::sum);
                for (MuscleGroup m : s.getExercise().getSecondaryMuscles()) {
                    if (m != s.getExercise().getMuscleGroup()) load.merge(m, 0.5, Double::sum);
                }
            }
        }
        return load.entrySet().stream()
                .sorted(Map.Entry.<MuscleGroup, Double>comparingByValue().reversed())
                .map(e -> new MuscleLoadDto(e.getKey().name(), e.getKey().getLabel(), round1(e.getValue())))
                .toList();
    }

    @Transactional(readOnly = true)
    public StatsDto stats(Long userId) {
        List<Workout> all = workouts.findByUser_IdOrderByStartedAtDesc(userId);
        LocalDate thisMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        Map<LocalDate, List<Workout>> byWeek = all.stream().collect(Collectors.groupingBy(
                w -> w.getStartedAt().toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))));
        List<WeekDto> weeks = new ArrayList<>();
        for (int i = 11; i >= 0; i--) {
            LocalDate start = thisMonday.minusWeeks(i);
            List<Workout> list = byWeek.getOrDefault(start, List.of());
            weeks.add(new WeekDto(start, list.size(), round1(list.stream().mapToDouble(TrainingService::volume).sum())));
        }
        // Racha: semanas seguidas con al menos un entreno (la actual cuenta si ya hay alguno)
        int streak = 0;
        LocalDate cursor = byWeek.containsKey(thisMonday) ? thisMonday : thisMonday.minusWeeks(1);
        while (byWeek.containsKey(cursor)) {
            streak++;
            cursor = cursor.minusWeeks(1);
        }

        Map<Long, RecordDto> records = new HashMap<>();
        for (Workout w : all) {
            for (WorkoutSet s : w.getSets()) {
                if (!TrainingDtos.weighted(s.getExercise()) || s.getReps() <= 0) continue;
                double rm = s.estimatedOneRepMax();
                RecordDto current = records.get(s.getExercise().getId());
                if (current == null || rm > current.oneRepMax()) {
                    records.put(s.getExercise().getId(), new RecordDto(s.getExercise().getId(), s.getExercise().getName(),
                            s.getWeightKg(), s.getReps(), round1(rm), w.getStartedAt()));
                }
            }
        }

        LocalDateTime monthAgo = LocalDateTime.now().minusDays(30);
        Map<String, Integer> muscles = new TreeMap<>();
        all.stream().filter(w -> w.getStartedAt().isAfter(monthAgo)).flatMap(w -> w.getSets().stream())
                .forEach(s -> muscles.merge(s.getExercise().getMuscleGroup().getLabel(), 1, Integer::sum));

        return new StatsDto(all.size(), byWeek.getOrDefault(thisMonday, List.of()).size(), streak,
                round1(all.stream().mapToDouble(TrainingService::volume).sum()), weeks,
                records.values().stream().sorted(Comparator.comparingDouble(RecordDto::oneRepMax).reversed()).limit(8).toList(),
                muscles.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                        .map(e -> new MuscleSetsDto(e.getKey(), e.getValue())).toList());
    }

    // ===================== Utilidades =====================

    private static String adaptedNote(String description, ClientProfiler.AdaptedRoutine adapted) {
        String note = "Adaptada a tu perfil: " + String.join("; ", adapted.changes()) + ".";
        String text = description == null || description.isBlank() ? note : description + "\n\n" + note;
        return text.length() > 300 ? text.substring(0, 299) + "…" : text;
    }

    private WorkoutDto toDto(Workout w, List<String> records) {
        Map<Exercise, List<WorkoutSet>> byExercise = w.getSets().stream()
                .collect(Collectors.groupingBy(WorkoutSet::getExercise, LinkedHashMap::new, Collectors.toList()));
        List<WorkoutExerciseDto> items = new ArrayList<>();
        byExercise.forEach((exercise, sets) -> {
            List<WorkoutSet> sorted = sets.stream().sorted(Comparator.comparingInt(WorkoutSet::getSetNumber)).toList();
            WorkoutSet best = sorted.stream().max(Comparator.comparingDouble(WorkoutSet::estimatedOneRepMax)).orElse(null);
            String bestText = best == null ? ""
                    : TrainingDtos.weighted(exercise) ? kg(best.getWeightKg()) + " kg × " + best.getReps()
                    : best.getReps() + (exercise.getEquipment() == Equipment.CARDIO ? " min" : " reps");
            items.add(new WorkoutExerciseDto(exercise.getId(), exercise.getName(), exercise.getMuscleGroup().getLabel(),
                    TrainingDtos.weighted(exercise),
                    sorted.stream().map(s -> new SetDto(s.getSetNumber(), s.getWeightKg(), s.getReps())).toList(), bestText));
        });
        return new WorkoutDto(w.getId(), w.getRoutine() == null ? null : w.getRoutine().getId(),
                w.getRoutine() == null ? null : w.getRoutine().getName(), w.getName(), w.getStartedAt(), w.getFinishedAt(),
                minutes(w), w.getNotes(), w.getSets().size(),
                w.getSets().stream().mapToInt(WorkoutSet::getReps).sum(), round1(volume(w)), items, records,
                muscleLoad(List.of(w)));
    }

    /** Volumen del entreno: suma de peso × repeticiones. */
    static double volume(Workout w) {
        return w.getSets().stream().mapToDouble(s -> s.getWeightKg().doubleValue() * s.getReps()).sum();
    }

    private static Map<Long, Double> bestOneRepMax(List<Workout> list) {
        Map<Long, Double> best = new HashMap<>();
        for (Workout w : list) {
            for (WorkoutSet s : w.getSets()) {
                best.merge(s.getExercise().getId(), s.estimatedOneRepMax(), Math::max);
            }
        }
        return best;
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static String kg(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private User user(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }
}
