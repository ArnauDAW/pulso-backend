package com.pulso.membership;

import java.math.BigDecimal;

/** Planes del gimnasio: cuota mensual y clases incluidas (null = sin límite). */
public enum MembershipPlan {
    PRUEBA("Prueba gratuita", new BigDecimal("0.00"), 2, "2 clases para probar, sin compromiso"),
    BONO_4("Bono 4", new BigDecimal("29.00"), 4, "4 clases al mes"),
    BONO_8("Bono 8", new BigDecimal("45.00"), 8, "8 clases al mes"),
    ILIMITADO("Ilimitado", new BigDecimal("59.00"), null, "Todas las clases que quieras");

    private final String label;
    private final BigDecimal monthlyPrice;
    private final Integer classesPerMonth;
    private final String summary;

    MembershipPlan(String label, BigDecimal monthlyPrice, Integer classesPerMonth, String summary) {
        this.label = label;
        this.monthlyPrice = monthlyPrice;
        this.classesPerMonth = classesPerMonth;
        this.summary = summary;
    }

    public String getLabel() { return label; }
    public BigDecimal getMonthlyPrice() { return monthlyPrice; }
    public Integer getClassesPerMonth() { return classesPerMonth; }
    public String getSummary() { return summary; }

    /** La prueba no se paga ni se renueva: sus clases cuentan en total, no por mes. */
    public boolean isTrial() { return this == PRUEBA; }
}
