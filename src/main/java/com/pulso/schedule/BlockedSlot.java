package com.pulso.schedule;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Horas en las que el gimnasio suspende las clases (evento, mantenimiento de sala, avería…). */
@Entity
@Table(name = "blocked_slots", indexes = @Index(name = "idx_blocked_slots_start", columnList = "start_time"))
public class BlockedSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Column(length = 120)
    private String reason;

    public Long getId() { return id; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
