package com.pulso.training;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Level;
import com.pulso.recommendation.RecommenderSettings;
import com.pulso.recommendation.RecommenderSettingsService;
import com.pulso.recommendation.SportProfile;
import com.pulso.recommendation.SportProfileRepository;
import com.pulso.training.engine.ClientProfiler;
import com.pulso.training.engine.RoutineModel;
import com.pulso.training.engine.RoutineModel.*;
import com.pulso.training.engine.RoutineRecommender;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Prepara los datos para {@link RoutineRecommender}, aplica o descarta sus sugerencias
 * y calcula las métricas del panel.
 */
@Service
public class TrainingRecommendationService {

    /** Las sugerencias aplicadas o descartadas no vuelven a salir en este tiempo. */
    private static final int HIDE_DAYS = 30;
    /** Datos de los demás socios (parte colaborativa): se recalculan cada 10 minutos. */
    private static final Duration OTHERS_TTL = Duration.ofMinutes(10);

    public record AdjustmentDto(String key, String kind, String kindLabel, long routineId, String routineName,
                                Long exerciseId, String exerciseName, String title, List<String> reasons,
                                Double newWeight, String newExerciseName, Integer repsMin, Integer repsMax) {
    }

    public record RoutineSuggestionDto(long templateId, String key, String name, String description, Goal goal,
                                       String goalLabel, Level level, String levelLabel, int daysPerWeek,
                                       double score, double contentScore, Double collaborativeScore,
                                       int neighborsUsed, List<String> reasons, List<String> warnings,
                                       List<String> exercises, int totalSets, List<PlanItemDto> plan,
                                       int estimatedMinutes, List<String> adaptations) {
    }

    /** Un ejercicio de la rutina ya adaptada al socio. */
    public record PlanItemDto(long exerciseId, String name, int sets, int repsMin, int repsMax, int restSeconds,
                              String replaces, boolean cardio) {
    }

    /** Tipo de cliente que sale de la encuesta y su pauta. */
    public record ClientTypeDto(String code, String label, String description, int maxSets, int repsMin, int repsMax,
                                int restSeconds, String maxImpact, String maxLevel, int sessionMinutes,
                                List<String> why, List<String> tips) {
        static ClientTypeDto from(ClientProfiler.Prescription p) {
            return p == null ? null : new ClientTypeDto(p.type().name(), p.type().getLabel(), p.type().getDescription(),
                    p.maxSets(), p.repsMin(), p.repsMax(), p.restSeconds(), p.maxImpact().name(), p.maxLevel().getLabel(),
                    p.sessionMinutes(), p.why(), p.tips());
        }
    }

    public record RecommendationsDto(boolean hasProfile, boolean profileComplete, Double bmi, String bmiLabel,
                                     double alpha, int workouts, int coldStartWorkouts, boolean coldStart,
                                     int neighborsFound, List<AdjustmentDto> adjustments,
                                     List<RoutineSuggestionDto> routines, ClientTypeDto clientType) {
    }

    public record SuggestionStat(String kind, String label, long applied, long dismissed) {
    }

    public record TemplateStat(long templateId, String name, long members, double workoutsPerWeek,
                               double progressionPercent) {
    }

    public record MetricsDto(RecommenderSettings settings, int days, long members, long profiles,
                             long profilesWithBody, long activeRoutines, long routinesFromTemplates,
                             long workoutsInPeriod, double workoutsPerActiveMemberWeek,
                             List<SuggestionStat> suggestions, double acceptanceRate,
                             List<TemplateStat> templates) {
    }

    private final ExerciseRepository exercises;
    private final RoutineRepository routines;
    private final WorkoutRepository workouts;
    private final SportProfileRepository profiles;
    private final SuggestionFeedbackRepository feedback;
    private final RecommenderSettingsService settingsService;
    private final UserRepository users;
    private final ActivityEventService activity;

    private volatile List<OtherMember> othersCache;
    private volatile LocalDateTime othersAt;

    public TrainingRecommendationService(ExerciseRepository exercises, RoutineRepository routines,
                                         WorkoutRepository workouts, SportProfileRepository profiles,
                                         SuggestionFeedbackRepository feedback,
                                         RecommenderSettingsService settingsService, UserRepository users,
                                         ActivityEventService activity) {
        this.exercises = exercises;
        this.routines = routines;
        this.workouts = workouts;
        this.profiles = profiles;
        this.feedback = feedback;
        this.settingsService = settingsService;
        this.users = users;
        this.activity = activity;
    }

    // ===================== Recomendaciones =====================

    @Transactional(readOnly = true)
    public RecommendationsDto forUser(Long userId, int limit, Double alphaOverride) {
        Computed c = compute(userId, limit, alphaOverride);
        return toDto(c);
    }

    private record Computed(Result result, Map<Long, Routine> templates, RecommenderSettings settings,
                            boolean hasProfile) {
    }

    private Computed compute(Long userId, int limit, Double alphaOverride) {
        RecommenderSettings s = settingsService.get();
        Map<Long, ExerciseInfo> library = exercises.findAll().stream()
                .collect(Collectors.toMap(Exercise::getId, TrainingRecommendationService::info));
        RoutineRecommender engine = new RoutineRecommender(List.copyOf(library.values()),
                new Settings(s.getAlphaBase(), s.getColdStartInteractions(), s.getNeighbors(), s.getMinCommon(),
                        s.getMaxPerCategory()));

        Optional<SportProfile> sp = profiles.findByUser_Id(userId);
        Profile profile = sp.map(TrainingRecommendationService::profile).orElse(null);

        List<RoutineInfo> active = routines.findByUser_IdOrderByActiveDescUpdatedAtDesc(userId).stream()
                .filter(Routine::isActive).map(r -> routineInfo(r, library)).toList();

        List<Session> history = workouts.findByUser_IdOrderByStartedAtDesc(userId).stream()
                .map(TrainingRecommendationService::session).toList();

        Map<Long, Routine> templateEntities = new LinkedHashMap<>();
        List<RoutineInfo> templates = new ArrayList<>();
        for (Routine t : routines.findByUserIsNullOrderByNameAsc()) {
            templateEntities.put(t.getId(), t);
            templates.add(routineInfo(t, library));
        }

        Set<String> hidden = feedback.findByUser_IdAndCreatedAtGreaterThanEqual(userId, LocalDateTime.now().minusDays(HIDE_DAYS))
                .stream().map(SuggestionFeedback::getSuggestionKey).collect(Collectors.toSet());
        List<RoutineInfo> visibleTemplates = templates.stream()
                .filter(t -> !hidden.contains(routineKey(t.id()))).toList();

        List<OtherMember> others = others().stream().filter(o -> o.userId() != userId).toList();
        Result result = engine.recommend(profile, active, history, visibleTemplates, others, hidden, limit, alphaOverride);
        return new Computed(result, templateEntities, s, sp.isPresent());
    }

    private RecommendationsDto toDto(Computed c) {
        Result r = c.result();
        List<AdjustmentDto> adjustments = r.adjustments().stream().map(a -> new AdjustmentDto(a.key(), a.kind().name(),
                a.kind().getLabel(), a.routineId(), a.routineName(), a.exerciseId(), a.exerciseName(), a.title(),
                a.reasons(), a.change().newWeight(), a.change().newExerciseName(), a.change().repsMin(),
                a.change().repsMax())).toList();
        List<RoutineSuggestionDto> suggestions = r.routines().stream().map(s -> {
            Routine t = c.templates().get(s.templateId());
            return new RoutineSuggestionDto(s.templateId(), routineKey(s.templateId()), s.name(),
                    t == null ? null : t.getDescription(), s.goal(), s.goal().getLabel(), s.level(),
                    s.level().getLabel(), s.daysPerWeek(), round3(s.score()), round3(s.contentScore()),
                    s.collaborativeScore() == null ? null : round3(s.collaborativeScore()), s.neighborsUsed(),
                    s.reasons(), s.warnings(),
                    t == null ? List.of() : t.getExercises().stream().map(x -> x.getExercise().getName()).toList(),
                    t == null ? 0 : t.getExercises().stream().mapToInt(RoutineExercise::getSets).sum(),
                    s.adapted().exercises().stream().map(x -> new PlanItemDto(x.exerciseId(), x.name(), x.sets(),
                            x.repsMin(), x.repsMax(), x.restSeconds(), x.replacedName(), x.cardio())).toList(),
                    s.adapted().estimatedMinutes(), s.adapted().changes());
        }).toList();
        return new RecommendationsDto(c.hasProfile(), r.profileComplete(), r.bmi() == null ? null : Math.round(r.bmi() * 10) / 10.0,
                r.bmiLabel(), round3(r.alpha()), r.workouts(), c.settings().getColdStartInteractions(), r.coldStart(),
                r.neighborsFound(), adjustments, suggestions, ClientTypeDto.from(r.prescription()));
    }

    static String routineKey(long templateId) {
        return "RUTINA:t" + templateId;
    }

    // ===================== Aplicar / descartar =====================

    @Transactional
    public void apply(Long userId, String key) {
        apply(userId, key, false);
    }

    /** byGym=true cuando lo aplica el gimnasio desde el panel en nombre del socio. */
    @Transactional
    public void apply(Long userId, String key, boolean byGym) {
        Computed c = compute(userId, 20, null);
        Adjustment a = c.result().adjustments().stream().filter(x -> x.key().equals(key)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Esta sugerencia ya no está disponible. Actualiza la página."));
        Routine routine = routines.findWithExercisesById(a.routineId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado la rutina"));
        if (routine.getUser() == null || !routine.getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    byGym ? "Esa rutina no es de este socio" : "Esta rutina no es tuya");
        }
        RoutineModel.Change ch = a.change();
        switch (a.kind()) {
            case SUBIR_PESO, BAJAR_PESO -> item(routine, a.routineExerciseId())
                    .setTargetWeightKg(BigDecimal.valueOf(ch.newWeight()));
            case CAMBIAR_EJERCICIO -> {
                RoutineExercise item = item(routine, a.routineExerciseId());
                item.setExercise(exercise(ch.newExerciseId()));
                item.setTargetWeightKg(null);
            }
            case AJUSTAR_REPETICIONES -> {
                RoutineExercise item = item(routine, a.routineExerciseId());
                item.setRepsMin(ch.repsMin());
                item.setRepsMax(ch.repsMax());
            }
            case ANADIR_EJERCICIO -> {
                Exercise ex = exercise(ch.newExerciseId());
                routine.addExercise(ex, ch.sets(), ch.repsMin(), ch.repsMax(),
                        ex.getMuscleGroup() == MuscleGroup.CARDIO ? 60 : 90, null);
            }
        }
        routines.save(routine);
        User user = routine.getUser();
        save(user, key, a.kind().name(), SuggestionFeedback.Action.APPLIED);
        activity.record("SUGGESTION_APPLIED", (byGym
                ? "El gimnasio ha ajustado la rutina «" + routine.getName() + "» de " + user.getName()
                : user.getName() + " ha aplicado una sugerencia en «" + routine.getName() + "»") + ": " + a.title(),
                null, user);
    }

    @Transactional
    public void dismiss(Long userId, String key) {
        if (key == null || key.isBlank() || key.length() > 160) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sugerencia no válida");
        }
        String kind = key.contains(":") ? key.substring(0, key.indexOf(':')) : key;
        save(users.findById(userId).orElseThrow(), key, kind, SuggestionFeedback.Action.DISMISSED);
    }

    /** El socio añade una rutina recomendada (cuenta como recomendación aceptada). */
    @Transactional
    public void recordRoutineAdopted(Long userId, long templateId) {
        save(users.findById(userId).orElseThrow(), routineKey(templateId), "RUTINA", SuggestionFeedback.Action.APPLIED);
    }

    private void save(User user, String key, String kind, SuggestionFeedback.Action action) {
        SuggestionFeedback f = new SuggestionFeedback();
        f.setUser(user);
        f.setSuggestionKey(key);
        f.setKind(kind);
        f.setAction(action);
        feedback.save(f);
    }

    private static RoutineExercise item(Routine routine, Long routineExerciseId) {
        return routine.getExercises().stream().filter(x -> x.getId().equals(routineExerciseId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Ese ejercicio ya no está en la rutina"));
    }

    private Exercise exercise(Long id) {
        return exercises.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ejercicio no encontrado"));
    }

    // ===================== Métricas del panel =====================

    @Transactional(readOnly = true)
    public MetricsDto metrics(int days) {
        LocalDateTime from = LocalDateTime.now().minusDays(days);
        Map<String, long[]> byKind = new LinkedHashMap<>();
        for (Object[] row : feedback.countByKindAndAction(from)) {
            long[] counts = byKind.computeIfAbsent((String) row[0], k -> new long[2]);
            counts[row[1] == SuggestionFeedback.Action.APPLIED ? 0 : 1] += ((Number) row[2]).longValue();
        }
        List<SuggestionStat> stats = byKind.entrySet().stream().map(e -> new SuggestionStat(e.getKey(), kindLabel(e.getKey()),
                e.getValue()[0], e.getValue()[1])).toList();
        long applied = stats.stream().mapToLong(SuggestionStat::applied).sum();
        long total = applied + stats.stream().mapToLong(SuggestionStat::dismissed).sum();

        List<SportProfile> allProfiles = profiles.findAll();
        List<Routine> memberRoutines = routines.findAll().stream().filter(r -> !r.isTemplate()).toList();
        long workoutsInPeriod = workouts.countByStartedAtGreaterThanEqual(from);
        long activeMembers = memberRoutines.stream().filter(Routine::isActive).map(r -> r.getUser().getId()).distinct().count();
        double perWeek = activeMembers == 0 ? 0 : workoutsInPeriod / (double) activeMembers / (days / 7.0);

        // Plantillas: socios que la usan, constancia y progreso (de la parte colaborativa)
        Map<Long, List<Outcome>> outcomes = new HashMap<>();
        for (OtherMember m : others()) m.outcomes().forEach((t, o) -> outcomes.computeIfAbsent(t, k -> new ArrayList<>()).add(o));
        List<TemplateStat> templates = routines.findByUserIsNullOrderByNameAsc().stream().map(t -> {
            List<Outcome> list = outcomes.getOrDefault(t.getId(), List.of());
            return new TemplateStat(t.getId(), t.getName(), list.size(),
                    round1(list.stream().mapToDouble(Outcome::workoutsPerWeek).average().orElse(0)),
                    round1(100 * list.stream().mapToDouble(Outcome::progression).average().orElse(0)));
        }).sorted(Comparator.comparingLong(TemplateStat::members).reversed()).toList();

        return new MetricsDto(settingsService.get(), days, users.count(), allProfiles.size(),
                allProfiles.stream().filter(p -> p.getHeightCm() != null && p.getWeightKg() != null).count(),
                memberRoutines.stream().filter(Routine::isActive).count(),
                memberRoutines.stream().filter(r -> r.getTemplate() != null).count(), workoutsInPeriod,
                round1(perWeek), stats, total == 0 ? 0 : round3(applied / (double) total), templates);
    }

    private static String kindLabel(String kind) {
        if ("RUTINA".equals(kind)) return "Rutina nueva";
        try {
            return RoutineModel.Kind.valueOf(kind).getLabel();
        } catch (IllegalArgumentException e) {
            return kind;
        }
    }

    // ===================== Parte colaborativa: los demás socios =====================

    /** Perfil y resultado con cada plantilla de todos los socios (con caché de 10 minutos). */
    List<OtherMember> others() {
        List<OtherMember> cached = othersCache;
        if (cached != null && othersAt != null && othersAt.plus(OTHERS_TTL).isAfter(LocalDateTime.now())) {
            return cached;
        }
        Map<Long, Profile> byUser = new HashMap<>();
        for (SportProfile p : profiles.findAll()) byUser.put(p.getUser().getId(), profile(p));

        // [userId, templateId, workoutId, startedAt, exerciseId, weight, reps]
        record Row(long user, long template, long workout, LocalDateTime date, long exercise, double rm) {
        }
        Map<Long, Map<Long, List<Row>>> rows = new HashMap<>();
        for (Object[] o : workouts.templateSetsSince(LocalDateTime.now().minusDays(180))) {
            double weight = ((BigDecimal) o[5]).doubleValue();
            int reps = ((Number) o[6]).intValue();
            Row row = new Row(((Number) o[0]).longValue(), ((Number) o[1]).longValue(), ((Number) o[2]).longValue(),
                    (LocalDateTime) o[3], ((Number) o[4]).longValue(), new SetLog(weight, reps).oneRepMax());
            rows.computeIfAbsent(row.user(), k -> new HashMap<>()).computeIfAbsent(row.template(), k -> new ArrayList<>()).add(row);
        }

        List<OtherMember> result = new ArrayList<>();
        rows.forEach((userId, byTemplate) -> {
            Profile profile = byUser.get(userId);
            if (profile == null) return;
            Map<Long, Outcome> outcomes = new HashMap<>();
            byTemplate.forEach((templateId, list) -> {
                Map<Long, LocalDateTime> sessions = new TreeMap<>();
                list.forEach(r -> sessions.put(r.workout(), r.date()));
                List<LocalDateTime> dates = sessions.values().stream().sorted().toList();
                int count = dates.size();
                double weeks = Math.max(1.0, (Duration.between(dates.get(0), dates.get(count - 1)).toDays() + 7) / 7.0);
                // Progreso: mejor 1RM de las 2 primeras sesiones de cada ejercicio frente a las 2 últimas
                Map<Long, TreeMap<LocalDateTime, Double>> perExercise = new HashMap<>();
                list.forEach(r -> perExercise.computeIfAbsent(r.exercise(), k -> new TreeMap<>()).merge(r.date(), r.rm(), Math::max));
                double gains = 0;
                int measured = 0;
                for (TreeMap<LocalDateTime, Double> series : perExercise.values()) {
                    if (series.size() < 4) continue;
                    List<Double> v = new ArrayList<>(series.values());
                    double first = Math.max(v.get(0), v.get(1));
                    double last = Math.max(v.get(v.size() - 1), v.get(v.size() - 2));
                    if (first > 0) {
                        gains += (last - first) / first;
                        measured++;
                    }
                }
                outcomes.put(templateId, new Outcome(count, count / weeks, measured == 0 ? 0 : gains / measured));
            });
            result.add(new OtherMember(userId, profile, outcomes));
        });
        othersCache = List.copyOf(result);
        othersAt = LocalDateTime.now();
        return othersCache;
    }

    /** Fuerza a recalcular la parte colaborativa (tras recargar datos, por ejemplo). */
    public void clearCache() {
        othersCache = null;
    }

    // ===================== Conversión a objetos del motor =====================

    static ExerciseInfo info(Exercise e) {
        return new ExerciseInfo(e.getId(), e.getName(), e.getMuscleGroup(), e.getSecondaryMuscles(), e.getEquipment(),
                e.getMechanics(), e.getLevel(), e.getImpact(), e.getStressedZones());
    }

    static Profile profile(SportProfile p) {
        return new Profile(p.getGoal(), p.getLevel(), p.getAvailableDays().size(), p.getInjuries(),
                p.getHeightCm() == null ? null : p.getHeightCm().doubleValue(),
                p.getWeightKg() == null ? null : p.getWeightKg().doubleValue(),
                p.getAge(), p.getSex(), p.getExperience(), p.getSessionMinutes());
    }

    /**
     * Plantilla adaptada al tipo de cliente del socio (para copiarla así), o null si no tiene perfil.
     */
    @Transactional(readOnly = true)
    public ClientProfiler.AdaptedRoutine adaptedTemplate(Long userId, Long templateId) {
        Optional<SportProfile> sp = profiles.findByUser_Id(userId);
        if (sp.isEmpty()) return null;
        Routine t = routines.findWithExercisesById(templateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado la rutina"));
        Map<Long, ExerciseInfo> library = exercises.findAll().stream()
                .collect(Collectors.toMap(Exercise::getId, TrainingRecommendationService::info));
        Profile profile = profile(sp.get());
        return new ClientProfiler(List.copyOf(library.values()))
                .adapt(routineInfo(t, library), profile, ClientProfiler.prescribe(profile));
    }

    private static RoutineInfo routineInfo(Routine r, Map<Long, ExerciseInfo> library) {
        List<PlannedExercise> items = r.getExercises().stream().map(x -> new PlannedExercise(x.getId(),
                library.get(x.getExercise().getId()), x.getSets(), x.getRepsMin(), x.getRepsMax(),
                x.getTargetWeightKg() == null ? null : x.getTargetWeightKg().doubleValue())).toList();
        return new RoutineInfo(r.getId(), r.getName(), r.getGoal(), r.getLevel(), r.getDaysPerWeek(),
                r.getTemplate() == null ? null : r.getTemplate().getId(), items);
    }

    private static Session session(Workout w) {
        Map<Long, List<SetLog>> sets = new LinkedHashMap<>();
        w.getSets().stream().sorted(Comparator.comparingInt(WorkoutSet::getSetNumber))
                .forEach(s -> sets.computeIfAbsent(s.getExercise().getId(), k -> new ArrayList<>())
                        .add(new SetLog(s.getWeightKg().doubleValue(), s.getReps())));
        return new Session(w.getStartedAt(), w.getRoutine() == null ? null : w.getRoutine().getId(), sets);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static double round3(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
