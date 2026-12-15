package com.pulso.fitness;

/** Tipo de clase del gimnasio. */
public enum ClassCategory {
    FUERZA("Fuerza"),
    HIIT("HIIT"),
    CARDIO("Cardio"),
    CICLO("Ciclo indoor"),
    YOGA("Yoga"),
    PILATES("Pilates"),
    BOXEO("Boxeo"),
    BAILE("Baile"),
    MOVILIDAD("Movilidad"),
    /** Tipo escrito por el admin que no está en la lista (el nombre va en category_label). */
    OTRA("Otra");

    private final String label;

    ClassCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** El tipo de la lista que se llama así (sin mirar mayúsculas ni tildes), o OTRA. */
    public static ClassCategory fromName(String name) {
        String n = normalize(name);
        for (ClassCategory c : values()) {
            if (c != OTRA && (normalize(c.label).equals(n) || c.name().equalsIgnoreCase(n))) return c;
        }
        return OTRA;
    }

    private static String normalize(String s) {
        return java.text.Normalizer.normalize(s == null ? "" : s.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase();
    }
}
