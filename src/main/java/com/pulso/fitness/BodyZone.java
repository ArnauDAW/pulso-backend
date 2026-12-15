package com.pulso.fitness;

/** Zonas del cuerpo: lesiones del socio y zonas que carga cada clase (la etiqueta lleva artículo). */
public enum BodyZone {
    RODILLA("la rodilla"),
    ESPALDA("la espalda"),
    HOMBRO("el hombro"),
    MUNECA("la muñeca"),
    TOBILLO("el tobillo"),
    CADERA("la cadera");

    private final String label;

    BodyZone(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
