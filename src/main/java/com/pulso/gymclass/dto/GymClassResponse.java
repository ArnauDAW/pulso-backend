package com.pulso.gymclass.dto;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.ClassCategory;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Impact;
import com.pulso.fitness.Level;
import com.pulso.gymclass.entity.GymClass;

import java.util.Set;

public record GymClassResponse(
        Long id,
        String name,
        String description,
        ClassCategory category,
        String categoryLabel,
        int intensity,
        Level level,
        Set<Goal> goals,
        Impact impact,
        Set<BodyZone> stressedZones,
        Integer durationMinutes,
        boolean active,
        com.pulso.fitness.ClassFormat format,
        String formatLabel,
        int maxCapacity,
        int defaultCapacity) {

    public static GymClassResponse from(GymClass c) {
        return new GymClassResponse(c.getId(), c.getName(), c.getDescription(), c.getCategory(),
                c.getCategoryName(), c.getIntensity(), c.getLevel(),
                c.getGoals(), c.getImpact(), c.getStressedZones(), c.getDurationMinutes(), c.isActive(),
                c.getFormat(), c.getFormat().getLabel(), c.getFormat().getMaxCapacity(), c.getFormat().getDefaultCapacity());
    }
}
