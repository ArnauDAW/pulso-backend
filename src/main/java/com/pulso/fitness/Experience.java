package com.pulso.fitness;

/** Cuánto tiempo lleva entrenando con pesas (pregunta de la encuesta inicial). */
public enum Experience {
    NUNCA("Nunca he entrenado", Level.PRINCIPIANTE),
    MENOS_6_MESES("Menos de 6 meses", Level.PRINCIPIANTE),
    HASTA_2_ANOS("Entre 6 meses y 2 años", Level.INTERMEDIO),
    MAS_2_ANOS("Más de 2 años", Level.AVANZADO);

    private final String label;
    private final Level level;

    Experience(String label, Level level) {
        this.label = label;
        this.level = level;
    }

    public String getLabel() {
        return label;
    }

    /** Nivel que le corresponde si el socio no elige otro. */
    public Level getLevel() {
        return level;
    }
}
