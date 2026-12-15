package com.pulso.finance.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Gasto fijo que se repite cada mes (alquiler, cuota de autónomo, internet…).
 * Cada mes, el día indicado, se crea automáticamente el gasto correspondiente
 * en la lista de gastos, así no hay que añadirlo a mano.
 */
@Entity
@Table(name = "recurring_expenses")
public class RecurringExpense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String concept;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ExpenseCategory category;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    // Día del mes en que se carga (1-31; en meses más cortos, el último día)
    @Column(name = "day_of_month", nullable = false)
    private int dayOfMonth;

    // Primer mes en que se aplica (día 1 de ese mes)
    @Column(name = "start_month", nullable = false)
    private LocalDate startMonth;

    // Último mes en que se aplica (opcional)
    @Column(name = "end_month")
    private LocalDate endMonth;

    // Último mes para el que ya se creó el gasto
    @Column(name = "last_generated_month")
    private LocalDate lastGeneratedMonth;

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 500)
    private String notes;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getConcept() { return concept; }
    public void setConcept(String concept) { this.concept = concept; }
    public ExpenseCategory getCategory() { return category; }
    public void setCategory(ExpenseCategory category) { this.category = category; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public int getDayOfMonth() { return dayOfMonth; }
    public void setDayOfMonth(int dayOfMonth) { this.dayOfMonth = dayOfMonth; }
    public LocalDate getStartMonth() { return startMonth; }
    public void setStartMonth(LocalDate startMonth) { this.startMonth = startMonth; }
    public LocalDate getEndMonth() { return endMonth; }
    public void setEndMonth(LocalDate endMonth) { this.endMonth = endMonth; }
    public LocalDate getLastGeneratedMonth() { return lastGeneratedMonth; }
    public void setLastGeneratedMonth(LocalDate lastGeneratedMonth) { this.lastGeneratedMonth = lastGeneratedMonth; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
