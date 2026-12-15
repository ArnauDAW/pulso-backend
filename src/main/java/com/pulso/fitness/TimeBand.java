package com.pulso.fitness;

import java.time.LocalTime;

/** Franjas del día en que el socio puede entrenar. */
public enum TimeBand {
    MANANA("por la mañana", LocalTime.of(6, 0), LocalTime.of(12, 0)),
    MEDIODIA("a mediodía", LocalTime.of(12, 0), LocalTime.of(16, 0)),
    TARDE("por la tarde", LocalTime.of(16, 0), LocalTime.of(20, 0)),
    NOCHE("por la noche", LocalTime.of(20, 0), LocalTime.of(23, 59));

    private final String label;
    private final LocalTime from;
    private final LocalTime to;

    TimeBand(String label, LocalTime from, LocalTime to) {
        this.label = label;
        this.from = from;
        this.to = to;
    }

    public String getLabel() {
        return label;
    }

    /** Franja a la que pertenece una hora de inicio. */
    public static TimeBand of(LocalTime time) {
        for (TimeBand band : values()) {
            if (!time.isBefore(band.from) && time.isBefore(band.to)) {
                return band;
            }
        }
        return time.isBefore(MANANA.from) ? MANANA : NOCHE;
    }
}
