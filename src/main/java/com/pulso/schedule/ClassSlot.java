package com.pulso.schedule;

import com.pulso.gymclass.entity.GymClass;

import jakarta.persistence.*;

import java.time.LocalTime;

/**
 * Hueco del horario semanal de clases: qué clase se da, qué día de la semana,
 * a qué hora, con qué monitor, en qué sala y con cuántas plazas.
 * Cada fecha que cae en ese día de la semana es una «sesión» que se puede reservar.
 */
@Entity
@Table(name = "class_slots")
public class ClassSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private GymClass gymClass;

    /** 1 = lunes … 7 = domingo. */
    @Column(name = "day_of_week", nullable = false)
    private int dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(nullable = false, length = 60)
    private String coach;

    @Column(nullable = false, length = 40)
    private String room;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false)
    private boolean active = true;

    public ClassSlot() {
    }

    public Long getId() { return id; }
    public GymClass getGymClass() { return gymClass; }
    public void setGymClass(GymClass gymClass) { this.gymClass = gymClass; }
    public int getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(int dayOfWeek) { this.dayOfWeek = dayOfWeek; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public String getCoach() { return coach; }
    public void setCoach(String coach) { this.coach = coach; }
    public String getRoom() { return room; }
    public void setRoom(String room) { this.room = room; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
