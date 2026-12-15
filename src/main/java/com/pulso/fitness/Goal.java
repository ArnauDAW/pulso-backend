package com.pulso.fitness;

/** Objetivo principal de entrenamiento del socio (y objetivos que trabaja cada clase). */
public enum Goal {
    PERDER_PESO("Perder peso"),
    GANAR_MUSCULO("Ganar músculo"),
    RESISTENCIA("Mejorar resistencia"),
    FLEXIBILIDAD("Flexibilidad y movilidad"),
    BIENESTAR("Salud y bienestar");

    private final String label;

    Goal(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
