package com.pulso.gymclass.dto;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.ClassCategory;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;

import jakarta.validation.constraints.*;

import java.util.Set;

public record GymClassRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 1000) String description,
        /** Tipo de la lista; si viene categoryName, manda categoryName. */
        ClassCategory category,
        /** Tipo escrito a mano (puede ser uno de la lista o uno nuevo). */
        @Size(max = 40) String categoryName,
        /** En grupo (por defecto), grupo reducido o entrenamiento personal. */
        com.pulso.fitness.ClassFormat format,
        @NotNull @Min(1) @Max(5) Integer intensity,
        @NotNull Level level,
        @NotEmpty Set<Goal> goals,
        @NotNull Impact impact,
        Set<BodyZone> stressedZones,
        @NotNull @Min(15) Integer durationMinutes) {
}
