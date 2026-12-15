package com.pulso.business;

/** Tipo de centro. Solo cambia los valores que se proponen al elegirlo en el panel. */
public enum BusinessType {
    GIMNASIO("Gimnasio"),
    CROSSFIT("Box de CrossFit"),
    YOGA_PILATES("Estudio de yoga y pilates"),
    ARTES_MARCIALES("Artes marciales"),
    ESTUDIO("Estudio boutique / entrenamiento personal"),
    OTRO("Otro");

    private final String label;

    BusinessType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
