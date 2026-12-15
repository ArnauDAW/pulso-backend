package com.pulso.training;

/** Grupo muscular principal de un ejercicio. */
public enum MuscleGroup {
    PECHO("Pecho", Region.EMPUJE),
    ESPALDA("Espalda", Region.TIRON),
    HOMBROS("Hombros", Region.EMPUJE),
    BICEPS("Bíceps", Region.TIRON),
    TRICEPS("Tríceps", Region.EMPUJE),
    CUADRICEPS("Cuádriceps", Region.PIERNA),
    ISQUIOS("Isquiotibiales", Region.PIERNA),
    GLUTEOS("Glúteos", Region.PIERNA),
    GEMELOS("Gemelos", Region.PIERNA),
    CORE("Core", Region.CORE),
    CARDIO("Cardio", Region.CARDIO);

    /** Bloque de entrenamiento al que pertenece (para el equilibrio de las rutinas). */
    public enum Region { EMPUJE, TIRON, PIERNA, CORE, CARDIO }

    private final String label;
    private final Region region;

    MuscleGroup(String label, Region region) {
        this.label = label;
        this.region = region;
    }

    public String getLabel() { return label; }
    public Region getRegion() { return region; }
    public boolean isLowerBody() { return region == Region.PIERNA; }
}
