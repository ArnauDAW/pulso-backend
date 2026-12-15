package com.pulso.gymclass.entity;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.ClassCategory;
import com.pulso.fitness.EnumSetConverter;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;

import jakarta.persistence.*;

import java.util.EnumSet;
import java.util.Set;

/**
 * Clase del gimnasio (yoga, HIIT, fuerza...). Sus atributos son los que usa el
 * recomendador por contenido: objetivos que trabaja, nivel, intensidad, impacto
 * y zonas del cuerpo que carga (para descartarla si el socio tiene una lesión).
 */
@Entity
@Table(name = "gym_classes")
public class GymClass {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClassCategory category;

    /** Nombre del tipo cuando el admin escribe uno que no está en la lista (category = OTRA). */
    @Column(name = "category_label", length = 40)
    private String categoryLabel;

    /** De 1 (suave) a 5 (muy intensa). */
    @Column(nullable = false)
    private int intensity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Level level;

    @Convert(converter = EnumSetConverter.Goals.class)
    @Column(nullable = false, length = 200)
    private Set<Goal> goals = EnumSet.noneOf(Goal.class);

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Impact impact;

    @Convert(converter = EnumSetConverter.Zones.class)
    @Column(name = "stressed_zones", nullable = false, length = 200)
    private Set<BodyZone> stressedZones = EnumSet.noneOf(BodyZone.class);

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    @Column(nullable = false)
    private boolean active = true;

    /** En grupo, grupo reducido o entrenamiento personal. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private com.pulso.fitness.ClassFormat format = com.pulso.fitness.ClassFormat.GRUPAL;

    public com.pulso.fitness.ClassFormat getFormat() { return format; }
    public void setFormat(com.pulso.fitness.ClassFormat format) { this.format = format; }

    /** Nombre del tipo que ve la gente: el escrito por el admin o el de la lista. */
    public String getCategoryName() {
        if (categoryLabel != null) return categoryLabel;
        return category == null ? null : category.getLabel();
    }

    public GymClass() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCategoryLabel() { return categoryLabel; }
    public void setCategoryLabel(String categoryLabel) { this.categoryLabel = categoryLabel; }
    public ClassCategory getCategory() { return category; }
    public void setCategory(ClassCategory category) { this.category = category; }
    public int getIntensity() { return intensity; }
    public void setIntensity(int intensity) { this.intensity = intensity; }
    public Level getLevel() { return level; }
    public void setLevel(Level level) { this.level = level; }
    public Set<Goal> getGoals() { return goals; }
    public void setGoals(Set<Goal> goals) { this.goals = goals == null || goals.isEmpty() ? EnumSet.noneOf(Goal.class) : EnumSet.copyOf(goals); }
    public Impact getImpact() { return impact; }
    public void setImpact(Impact impact) { this.impact = impact; }
    public Set<BodyZone> getStressedZones() { return stressedZones; }
    public void setStressedZones(Set<BodyZone> zones) { this.stressedZones = zones == null || zones.isEmpty() ? EnumSet.noneOf(BodyZone.class) : EnumSet.copyOf(zones); }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
