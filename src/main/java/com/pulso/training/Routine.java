package com.pulso.training;

import com.pulso.fitness.Goal;
import com.pulso.fitness.Level;
import com.pulso.user.entity.User;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Rutina de entrenamiento. Sin socio es una plantilla del gimnasio; con socio es suya
 * (creada desde cero o copiada de una plantilla, que queda en {@code template}).
 */
@Entity
@Table(name = "routines")
public class Routine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 300)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Goal goal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Level level;

    @Column(name = "days_per_week", nullable = false)
    private int daysPerWeek;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    private Routine template;

    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "routine", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<RoutineExercise> exercises = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public boolean isTemplate() { return user == null; }

    /** Añade un ejercicio al final. */
    public RoutineExercise addExercise(Exercise exercise, int sets, int repsMin, int repsMax, int restSeconds,
                                       java.math.BigDecimal targetWeight) {
        RoutineExercise item = new RoutineExercise();
        item.setRoutine(this);
        item.setExercise(exercise);
        item.setPosition(exercises.size());
        item.setSets(sets);
        item.setRepsMin(repsMin);
        item.setRepsMax(repsMax);
        item.setRestSeconds(restSeconds);
        item.setTargetWeightKg(targetWeight);
        exercises.add(item);
        return item;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Goal getGoal() { return goal; }
    public void setGoal(Goal goal) { this.goal = goal; }
    public Level getLevel() { return level; }
    public void setLevel(Level level) { this.level = level; }
    public int getDaysPerWeek() { return daysPerWeek; }
    public void setDaysPerWeek(int daysPerWeek) { this.daysPerWeek = daysPerWeek; }
    public Routine getTemplate() { return template; }
    public void setTemplate(Routine template) { this.template = template; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public List<RoutineExercise> getExercises() { return exercises; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
