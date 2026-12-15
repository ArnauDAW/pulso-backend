package com.pulso.schedule;

import jakarta.persistence.*;
import java.time.LocalTime;

/**
 * Horario de un día de la semana: turno de mañana y de tarde. Un turno vacío
 * (inicio y fin nulos) no abre; si los dos están vacíos, ese día se cierra.
 */
@Entity
@Table(name = "opening_hours")
public class OpeningHours {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 1 = lunes … 7 = domingo (java.time.DayOfWeek)
    @Column(name = "day_of_week", nullable = false, unique = true)
    private int dayOfWeek;

    @Column(name = "morning_start")
    private LocalTime morningStart;

    @Column(name = "morning_end")
    private LocalTime morningEnd;

    @Column(name = "afternoon_start")
    private LocalTime afternoonStart;

    @Column(name = "afternoon_end")
    private LocalTime afternoonEnd;

    public OpeningHours() {
    }

    public OpeningHours(int dayOfWeek, LocalTime morningStart, LocalTime morningEnd,
            LocalTime afternoonStart, LocalTime afternoonEnd) {
        this.dayOfWeek = dayOfWeek;
        this.morningStart = morningStart;
        this.morningEnd = morningEnd;
        this.afternoonStart = afternoonStart;
        this.afternoonEnd = afternoonEnd;
    }

    public Long getId() { return id; }
    public int getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(int dayOfWeek) { this.dayOfWeek = dayOfWeek; }
    public LocalTime getMorningStart() { return morningStart; }
    public void setMorningStart(LocalTime morningStart) { this.morningStart = morningStart; }
    public LocalTime getMorningEnd() { return morningEnd; }
    public void setMorningEnd(LocalTime morningEnd) { this.morningEnd = morningEnd; }
    public LocalTime getAfternoonStart() { return afternoonStart; }
    public void setAfternoonStart(LocalTime afternoonStart) { this.afternoonStart = afternoonStart; }
    public LocalTime getAfternoonEnd() { return afternoonEnd; }
    public void setAfternoonEnd(LocalTime afternoonEnd) { this.afternoonEnd = afternoonEnd; }
}
