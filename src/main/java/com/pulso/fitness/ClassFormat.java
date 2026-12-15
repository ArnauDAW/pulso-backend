package com.pulso.fitness;

/**
 * Cuánta gente comparte una sesión. Una sesión personal es una sesión normal con 1 o 2
 * plazas: se reserva, se cancela y se cobra igual que una clase en grupo.
 */
public enum ClassFormat {
    GRUPAL("En grupo", 200, 20),
    REDUCIDO("Grupo reducido", 8, 6),
    PERSONAL("Entrenamiento personal", 2, 1);

    private final String label;
    private final int maxCapacity;
    private final int defaultCapacity;

    ClassFormat(String label, int maxCapacity, int defaultCapacity) {
        this.label = label;
        this.maxCapacity = maxCapacity;
        this.defaultCapacity = defaultCapacity;
    }

    public String getLabel() { return label; }
    public int getMaxCapacity() { return maxCapacity; }
    public int getDefaultCapacity() { return defaultCapacity; }
}
