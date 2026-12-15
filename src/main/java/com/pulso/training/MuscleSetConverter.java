package com.pulso.training;

import com.pulso.fitness.EnumSetConverter;

/** Músculos secundarios de un ejercicio en una columna de texto. */
@jakarta.persistence.Converter
public class MuscleSetConverter extends EnumSetConverter<MuscleGroup> {
    public MuscleSetConverter() {
        super(MuscleGroup.class);
    }
}
