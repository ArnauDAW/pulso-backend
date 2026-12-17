package com.pulso.training;

import com.pulso.recommendation.RecommenderSettings;
import com.pulso.recommendation.RecommenderSettingsService;
import com.pulso.recommendation.SportProfileService;
import com.pulso.recommendation.SportProfileService.ProfileDto;
import com.pulso.training.TrainingDtos.*;
import com.pulso.training.TrainingRecommendationService.MetricsDto;
import com.pulso.training.TrainingRecommendationService.RecommendationsDto;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Entrenamiento: biblioteca de ejercicios, rutinas, registro de entrenos, perfil deportivo
 * y recomendador de rutinas. Las rutas /api/admin/** son del administrador.
 */
@RestController
public class TrainingController {

    public record KeyRequest(@NotBlank String key) {
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    public record SettingsRequest(@NotNull Double alphaBase, @NotNull Integer coldStartInteractions,
                                  @NotNull Integer neighbors, @NotNull Integer minCommon,
                                  @NotNull Integer maxPerCategory) {
    }

    private final TrainingService training;
    private final TrainingRecommendationService recommender;
    private final SportProfileService profiles;
    private final RecommenderSettingsService settings;
    private final UserRepository users;

    public TrainingController(TrainingService training, TrainingRecommendationService recommender,
                              SportProfileService profiles, RecommenderSettingsService settings, UserRepository users) {
        this.training = training;
        this.recommender = recommender;
        this.profiles = profiles;
        this.settings = settings;
        this.users = users;
    }

    // ===================== Biblioteca y plantillas =====================

    @GetMapping("/api/exercises")
    public List<ExerciseDto> exercises() {
        return training.exercises();
    }

    @GetMapping("/api/routines/templates")
    public List<RoutineDto> templates() {
        return training.templates();
    }

    // ===================== Rutinas del socio =====================

    @GetMapping("/api/routines")
    public List<RoutineDto> mine(Authentication auth) {
        return training.myRoutines(me(auth).getId());
    }

    @GetMapping("/api/routines/{id}")
    public RoutineDto one(@PathVariable Long id, Authentication auth) {
        User user = me(auth);
        return training.routine(id, user.getId(), "ADMIN".equals(user.getRole().name()));
    }

    @PostMapping("/api/routines")
    @ResponseStatus(HttpStatus.CREATED)
    public RoutineDto create(@Valid @RequestBody RoutineRequest request, Authentication auth) {
        return training.create(me(auth).getId(), request);
    }

    @PutMapping("/api/routines/{id}")
    public RoutineDto update(@PathVariable Long id, @Valid @RequestBody RoutineRequest request, Authentication auth) {
        return training.update(id, me(auth).getId(), false, request);
    }

    @PatchMapping("/api/routines/{id}/active")
    public RoutineDto active(@PathVariable Long id, @Valid @RequestBody ActiveRequest request, Authentication auth) {
        return training.setActive(id, me(auth).getId(), request.active());
    }

    @DeleteMapping("/api/routines/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        training.delete(id, me(auth).getId(), false);
    }

    /**
     * Copia una plantilla; recommended=true si viene de las recomendaciones (métrica).
     * Con adapt=true (por defecto) se copia adaptada al tipo de cliente del socio.
     */
    @PostMapping("/api/routines/from-template/{templateId}")
    @ResponseStatus(HttpStatus.CREATED)
    public RoutineDto fromTemplate(@PathVariable Long templateId,
                                   @RequestParam(defaultValue = "false") boolean recommended,
                                   @RequestParam(defaultValue = "true") boolean adapt, Authentication auth) {
        Long userId = me(auth).getId();
        RoutineDto copy = training.copyTemplate(templateId, userId,
                adapt ? recommender.adaptedTemplate(userId, templateId) : null);
        if (recommended) recommender.recordRoutineAdopted(userId, templateId);
        return copy;
    }

    // ===================== Entrenos =====================

    @PostMapping("/api/workouts")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkoutDto log(@Valid @RequestBody WorkoutRequest request, Authentication auth) {
        return training.logWorkout(me(auth).getId(), request);
    }

    @GetMapping("/api/workouts")
    public List<WorkoutDto> history(@RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return training.history(me(auth).getId(), Math.max(1, Math.min(limit, 100)));
    }

    @DeleteMapping("/api/workouts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWorkout(@PathVariable Long id, Authentication auth) {
        training.deleteWorkout(id, me(auth).getId());
    }

    @GetMapping("/api/workouts/last-sets")
    public List<LastSetsDto> lastSets(Authentication auth) {
        return training.lastSets(me(auth).getId());
    }

    @GetMapping("/api/workouts/progress")
    public List<ProgressPointDto> progress(@RequestParam Long exerciseId, Authentication auth) {
        return training.progress(me(auth).getId(), exerciseId);
    }

    /** Registro semanal: ?start=AAAA-MM-DD (cualquier día de la semana); sin fecha, la actual. */
    @GetMapping("/api/workouts/exercises")
    public List<ExerciseHistoryDto> exerciseHistory(Authentication auth) {
        return training.exerciseHistory(me(auth).getId());
    }

    @GetMapping("/api/workouts/week")
    public WeekSummaryDto week(@RequestParam(required = false) java.time.LocalDate start, Authentication auth) {
        return training.week(me(auth).getId(), start);
    }

    @GetMapping("/api/workouts/stats")
    public StatsDto stats(Authentication auth) {
        return training.stats(me(auth).getId());
    }

    // ===================== Perfil y recomendaciones =====================

    @GetMapping("/api/profile/sport")
    public ResponseEntity<ProfileDto> myProfile(Authentication auth) {
        return profiles.find(me(auth).getId()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/api/profile/sport")
    public ProfileDto saveProfile(@Valid @RequestBody ProfileDto request, Authentication auth) {
        return profiles.save(me(auth).getId(), request);
    }

    @GetMapping("/api/training/recommendations")
    public RecommendationsDto recommendations(@RequestParam(defaultValue = "4") int limit, Authentication auth) {
        return recommender.forUser(me(auth).getId(), Math.max(1, Math.min(limit, 10)), null);
    }

    @PostMapping("/api/training/suggestions/apply")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void apply(@Valid @RequestBody KeyRequest request, Authentication auth) {
        recommender.apply(me(auth).getId(), request.key());
    }

    @PostMapping("/api/training/suggestions/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@Valid @RequestBody KeyRequest request, Authentication auth) {
        recommender.dismiss(me(auth).getId(), request.key());
    }

    // ===================== Administración =====================

    @PostMapping("/api/admin/routines/templates")
    @ResponseStatus(HttpStatus.CREATED)
    public RoutineDto createTemplate(@Valid @RequestBody RoutineRequest request) {
        return training.create(null, request);
    }

    @PutMapping("/api/admin/routines/templates/{id}")
    public RoutineDto updateTemplate(@PathVariable Long id, @Valid @RequestBody RoutineRequest request) {
        return training.update(id, null, true, request);
    }

    @DeleteMapping("/api/admin/routines/templates/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTemplate(@PathVariable Long id) {
        training.delete(id, null, true);
    }

    @GetMapping("/api/admin/recommender/metrics")
    public MetricsDto metrics(@RequestParam(defaultValue = "30") int days) {
        return recommender.metrics(Math.max(1, Math.min(days, 365)));
    }

    @PutMapping("/api/admin/recommender/settings")
    public RecommenderSettings updateSettings(@Valid @RequestBody SettingsRequest r) {
        RecommenderSettings saved = settings.update(r.alphaBase(), r.coldStartInteractions(), r.neighbors(),
                r.minCommon(), r.maxPerCategory());
        recommender.clearCache();
        return saved;
    }

    /** Lo que vería un socio (simulador del panel: alphaBase opcional, no se guarda). */
    @GetMapping("/api/admin/recommender/users/{userId}")
    public RecommendationsDto forMember(@PathVariable Long userId, @RequestParam(defaultValue = "4") int limit,
                                        @RequestParam(required = false) Double alphaBase) {
        Double alpha = alphaBase == null ? null : Math.max(0, Math.min(1, alphaBase));
        return recommender.forUser(userId, Math.max(1, Math.min(limit, 10)), alpha);
    }

    @GetMapping("/api/admin/recommender/users/{userId}/profile")
    public ResponseEntity<ProfileDto> memberProfile(@PathVariable Long userId) {
        return profiles.find(userId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/api/admin/recommender/users/{userId}/routines")
    public List<RoutineDto> memberRoutines(@PathVariable Long userId) {
        return training.myRoutines(userId);
    }

    /** El gimnasio aplica en la rutina del socio un cambio que le propone el recomendador. */
    @PostMapping("/api/admin/recommender/users/{userId}/suggestions/apply")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void applyForMember(@PathVariable Long userId, @Valid @RequestBody KeyRequest request) {
        recommender.apply(userId, request.key(), true);
    }

    /** El gimnasio descarta un cambio propuesto: no se le vuelve a proponer en 30 días. */
    @PostMapping("/api/admin/recommender/users/{userId}/suggestions/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismissForMember(@PathVariable Long userId, @Valid @RequestBody KeyRequest request) {
        recommender.dismiss(userId, request.key());
    }

    /** El gimnasio le pone al socio una rutina del gimnasio, adaptada a su perfil. */
    @PostMapping("/api/admin/recommender/users/{userId}/routines/from-template/{templateId}")
    @ResponseStatus(HttpStatus.CREATED)
    public RoutineDto assignToMember(@PathVariable Long userId, @PathVariable Long templateId,
                                     @RequestParam(defaultValue = "false") boolean recommended) {
        RoutineDto copy = training.copyTemplate(templateId, userId, recommender.adaptedTemplate(userId, templateId), true);
        if (recommended) recommender.recordRoutineAdopted(userId, templateId);
        return copy;
    }

    /** Archiva (o recupera) una rutina del socio. */
    @PatchMapping("/api/admin/recommender/users/{userId}/routines/{routineId}/active")
    public RoutineDto memberRoutineActive(@PathVariable Long userId, @PathVariable Long routineId,
                                          @Valid @RequestBody ActiveRequest request) {
        return training.setActive(routineId, userId, request.active());
    }

    private User me(Authentication auth) {
        if (auth == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Debes iniciar sesión");
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
    }
}
