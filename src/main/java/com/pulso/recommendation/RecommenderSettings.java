package com.pulso.recommendation;

import jakarta.persistence.*;

/**
 * Parámetros del recomendador, ajustables desde el panel (una sola fila, id = 1).
 */
@Entity
@Table(name = "recommender_settings")
public class RecommenderSettings {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    /** Peso del contenido cuando el socio ya tiene historial suficiente (0–1). */
    @Column(name = "alpha_base", nullable = false)
    private double alphaBase = 0.5;

    /** Clases a las que hay que haber ido para dejar de estar en «arranque en frío». */
    @Column(name = "cold_start_interactions", nullable = false)
    private int coldStartInteractions = 8;

    /** Vecinos (socios parecidos) que se usan en la parte colaborativa. */
    @Column(nullable = false)
    private int neighbors = 25;

    /** Clases en común mínimas para comparar a dos socios. */
    @Column(name = "min_common", nullable = false)
    private int minCommon = 2;

    /** Máximo de clases de la misma categoría en la lista (diversidad). */
    @Column(name = "max_per_category", nullable = false)
    private int maxPerCategory = 2;

    public Long getId() { return id; }
    public double getAlphaBase() { return alphaBase; }
    public void setAlphaBase(double alphaBase) { this.alphaBase = alphaBase; }
    public int getColdStartInteractions() { return coldStartInteractions; }
    public void setColdStartInteractions(int v) { this.coldStartInteractions = v; }
    public int getNeighbors() { return neighbors; }
    public void setNeighbors(int neighbors) { this.neighbors = neighbors; }
    public int getMinCommon() { return minCommon; }
    public void setMinCommon(int minCommon) { this.minCommon = minCommon; }
    public int getMaxPerCategory() { return maxPerCategory; }
    public void setMaxPerCategory(int maxPerCategory) { this.maxPerCategory = maxPerCategory; }
}
