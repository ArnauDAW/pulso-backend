package com.pulso.fitness;

import jakarta.persistence.AttributeConverter;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Guarda un conjunto de valores de un enum en una sola columna de texto,
 * separados por comas (p. ej. "RODILLA,ESPALDA"). Suficiente para conjuntos pequeños.
 */
public abstract class EnumSetConverter<E extends Enum<E>> implements AttributeConverter<Set<E>, String> {

    private final Class<E> type;

    protected EnumSetConverter(Class<E> type) {
        this.type = type;
    }

    @Override
    public String convertToDatabaseColumn(Set<E> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }

    @Override
    public Set<E> convertToEntityAttribute(String column) {
        EnumSet<E> result = EnumSet.noneOf(type);
        if (column == null || column.isBlank()) {
            return result;
        }
        Arrays.stream(column.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .forEach(value -> result.add(Enum.valueOf(type, value)));
        return result;
    }

    @jakarta.persistence.Converter
    public static class Goals extends EnumSetConverter<Goal> {
        public Goals() {
            super(Goal.class);
        }
    }

    @jakarta.persistence.Converter
    public static class Zones extends EnumSetConverter<BodyZone> {
        public Zones() {
            super(BodyZone.class);
        }
    }

    @jakarta.persistence.Converter
    public static class Bands extends EnumSetConverter<TimeBand> {
        public Bands() {
            super(TimeBand.class);
        }
    }

    @jakarta.persistence.Converter
    public static class Days extends EnumSetConverter<java.time.DayOfWeek> {
        public Days() {
            super(java.time.DayOfWeek.class);
        }
    }
}
