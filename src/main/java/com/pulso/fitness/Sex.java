package com.pulso.fitness;

/** Sexo que indica el socio en la encuesta (opcional). Solo afina el parecido entre socios. */
public enum Sex {
    HOMBRE("Hombre"),
    MUJER("Mujer"),
    OTRO("Prefiero no decirlo");

    private final String label;

    Sex(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
