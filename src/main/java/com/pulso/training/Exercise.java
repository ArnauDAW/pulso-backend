package com.pulso.training;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.EnumSetConverter;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;

import jakarta.persistence.*;

import java.util.EnumSet;
import java.util.Set;

/** Ejercicio de la biblioteca del gimnasio. */
@Entity
@Table(name = "exercises")
public class Exercise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "muscle_group", nullable = false, length = 20)
    private MuscleGroup muscleGroup;

    @Convert(converter = MuscleSetConverter.class)
    @Column(name = "secondary_muscles", nullable = false, length = 120)
    private Set<MuscleGroup> secondaryMuscles = EnumSet.noneOf(MuscleGroup.class);

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Equipment equipment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Mechanics mechanics;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Level level;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Impact impact;

    @Convert(converter = EnumSetConverter.Zones.class)
    @Column(name = "stressed_zones", nullable = false, length = 100)
    private Set<BodyZone> stressedZones = EnumSet.noneOf(BodyZone.class);

    @Column(length = 300)
    private String description;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public MuscleGroup getMuscleGroup() { return muscleGroup; }
    public void setMuscleGroup(MuscleGroup muscleGroup) { this.muscleGroup = muscleGroup; }
    public Set<MuscleGroup> getSecondaryMuscles() { return secondaryMuscles; }
    public void setSecondaryMuscles(Set<MuscleGroup> m) { this.secondaryMuscles = m == null || m.isEmpty() ? EnumSet.noneOf(MuscleGroup.class) : EnumSet.copyOf(m); }
    public Equipment getEquipment() { return equipment; }
    public void setEquipment(Equipment equipment) { this.equipment = equipment; }
    public Mechanics getMechanics() { return mechanics; }
    public void setMechanics(Mechanics mechanics) { this.mechanics = mechanics; }
    public Level getLevel() { return level; }
    public void setLevel(Level level) { this.level = level; }
    public Impact getImpact() { return impact; }
    public void setImpact(Impact impact) { this.impact = impact; }
    public Set<BodyZone> getStressedZones() { return stressedZones; }
    public void setStressedZones(Set<BodyZone> z) { this.stressedZones = z == null || z.isEmpty() ? EnumSet.noneOf(BodyZone.class) : EnumSet.copyOf(z); }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
