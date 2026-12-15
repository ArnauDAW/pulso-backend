package com.pulso.training;

/** Material que necesita un ejercicio. */
public enum Equipment {
    BARRA("Barra"),
    MANCUERNAS("Mancuernas"),
    MAQUINA("Máquina"),
    POLEA("Polea"),
    PESO_CORPORAL("Peso corporal"),
    KETTLEBELL("Kettlebell"),
    CARDIO("Máquina de cardio");

    private final String label;

    Equipment(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }
}
