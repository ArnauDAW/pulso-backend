package com.pulso.recommendation;

import com.pulso.fitness.BodyZone;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.pulso.fitness.EnumSetConverter;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Experience;
import com.pulso.fitness.Level;
import com.pulso.fitness.Sex;
import com.pulso.fitness.TimeBand;
import com.pulso.user.entity.User;

import jakarta.persistence.*;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Perfil deportivo que rellena el socio: es la entrada del recomendador de rutinas.
 */
@Entity
@Table(name = "sport_profiles")
public class SportProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Goal goal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Level level;

    /** Intensidad preferida, de 1 a 5. */
    @Column(name = "preferred_intensity", nullable = false)
    private int preferredIntensity;

    @Convert(converter = EnumSetConverter.Days.class)
    @Column(name = "available_days", nullable = false, length = 100)
    private Set<DayOfWeek> availableDays = EnumSet.noneOf(DayOfWeek.class);

    @Convert(converter = EnumSetConverter.Bands.class)
    @Column(name = "time_bands", nullable = false, length = 100)
    private Set<TimeBand> timeBands = EnumSet.noneOf(TimeBand.class);

    @Convert(converter = EnumSetConverter.Zones.class)
    @Column(nullable = false, length = 100)
    private Set<BodyZone> injuries = EnumSet.noneOf(BodyZone.class);

    /** Altura en centímetros (con el peso, da el IMC que usa el recomendador de rutinas). */
    @Column(name = "height_cm")
    private Integer heightCm;

    @Column(name = "weight_kg", precision = 5, scale = 1)
    private java.math.BigDecimal weightKg;

    /** Año de nacimiento (de la edad que pone en la encuesta). */
    @Column(name = "birth_year")
    @JdbcTypeCode(SqlTypes.SMALLINT)
    private Integer birthYear;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Sex sex;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Experience experience;

    /** Minutos que puede dedicar a cada sesión. */
    @Column(name = "session_minutes")
    @JdbcTypeCode(SqlTypes.SMALLINT)
    private Integer sessionMinutes;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Goal getGoal() { return goal; }
    public void setGoal(Goal goal) { this.goal = goal; }
    public Level getLevel() { return level; }
    public void setLevel(Level level) { this.level = level; }
    public int getPreferredIntensity() { return preferredIntensity; }
    public void setPreferredIntensity(int preferredIntensity) { this.preferredIntensity = preferredIntensity; }
    public Set<DayOfWeek> getAvailableDays() { return availableDays; }
    public void setAvailableDays(Set<DayOfWeek> days) { this.availableDays = days == null || days.isEmpty() ? EnumSet.noneOf(DayOfWeek.class) : EnumSet.copyOf(days); }
    public Set<TimeBand> getTimeBands() { return timeBands; }
    public void setTimeBands(Set<TimeBand> bands) { this.timeBands = bands == null || bands.isEmpty() ? EnumSet.noneOf(TimeBand.class) : EnumSet.copyOf(bands); }
    public Set<BodyZone> getInjuries() { return injuries; }
    public void setInjuries(Set<BodyZone> zones) { this.injuries = zones == null || zones.isEmpty() ? EnumSet.noneOf(BodyZone.class) : EnumSet.copyOf(zones); }
    public Integer getHeightCm() { return heightCm; }
    public void setHeightCm(Integer heightCm) { this.heightCm = heightCm; }
    public java.math.BigDecimal getWeightKg() { return weightKg; }
    public void setWeightKg(java.math.BigDecimal weightKg) { this.weightKg = weightKg; }
    public Integer getBirthYear() { return birthYear; }
    public void setBirthYear(Integer birthYear) { this.birthYear = birthYear; }
    public Sex getSex() { return sex; }
    public void setSex(Sex sex) { this.sex = sex; }
    public Experience getExperience() { return experience; }
    public void setExperience(Experience experience) { this.experience = experience; }
    public Integer getSessionMinutes() { return sessionMinutes; }
    public void setSessionMinutes(Integer sessionMinutes) { this.sessionMinutes = sessionMinutes; }

    /** Edad este año, o null si no la ha dicho. */
    public Integer getAge() { return birthYear == null ? null : java.time.Year.now().getValue() - birthYear; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
