package com.pulso.booking.entity;

import com.pulso.gymclass.entity.GymClass;
import com.pulso.schedule.ClassSlot;
import com.pulso.user.entity.User;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Reserva de una plaza en una sesión de clase (una clase del horario semanal en
 * una fecha concreta). Tras asistir, el socio puede valorarla de 1 a 5: esas
 * valoraciones y la asistencia son los datos del recomendador colaborativo.
 */
@Entity
@Table(name = "bookings", indexes = {
        @Index(name = "idx_bookings_start_time", columnList = "start_time"),
        @Index(name = "idx_bookings_client", columnList = "client_id"),
        @Index(name = "idx_bookings_status_start", columnList = "status, start_time")
})
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private User client;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private GymClass gymClass;

    /** Hueco del horario semanal al que pertenece (monitor y sala). Nulo si se borró del horario. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id")
    private ClassSlot slot;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(length = 500)
    private String notes;

    /** Valoración del socio tras asistir (1–5). */
    @Column
    private Integer rating;

    @Column(name = "rated_at")
    private LocalDateTime ratedAt;

    /** Cancelada por el socio con menos de 2 horas de antelación: gasta la clase de su plan. */
    @Column(name = "late_cancellation", nullable = false)
    private boolean lateCancellation;

    /** Cancelada porque el gimnasio suspendió la sesión: no gasta clase del plan. */
    @Column(name = "cancelled_by_gym", nullable = false)
    private boolean cancelledByGym;

    /** Clase particular a la carta (sin sesión del horario semanal). */
    @Column(name = "private_session", nullable = false)
    private boolean privateSession;

    /** Monitor de la clase particular (en las de grupo sale de la sesión). */
    @Column(length = 80)
    private String coach;

    /** Grupo de entreno que hizo la reserva (null si la hizo el socio o recepción). Pocos grupos: EAGER. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "group_id")
    private com.pulso.group.TrainingGroup group;

    /** Respuesta del socio a una reserva de grupo: null sin responder, true va, false no va. */
    @Column(name = "attendance_confirmed")
    private Boolean attendanceConfirmed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Booking() {
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (status == null) {
            status = BookingStatus.CONFIRMED;
        }
    }

    public Long getId() { return id; }
    public User getClient() { return client; }
    public void setClient(User client) { this.client = client; }
    public GymClass getGymClass() { return gymClass; }
    public void setGymClass(GymClass gymClass) { this.gymClass = gymClass; }
    public ClassSlot getSlot() { return slot; }
    public void setSlot(ClassSlot slot) { this.slot = slot; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }
    public LocalDateTime getRatedAt() { return ratedAt; }
    public void setRatedAt(LocalDateTime ratedAt) { this.ratedAt = ratedAt; }
    public boolean isLateCancellation() { return lateCancellation; }
    public void setLateCancellation(boolean lateCancellation) { this.lateCancellation = lateCancellation; }
    public boolean isCancelledByGym() { return cancelledByGym; }
    public void setCancelledByGym(boolean cancelledByGym) { this.cancelledByGym = cancelledByGym; }
    public boolean isPrivateSession() { return privateSession; }
    public void setPrivateSession(boolean privateSession) { this.privateSession = privateSession; }
    public String getCoach() { return coach; }
    public void setCoach(String coach) { this.coach = coach; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    /** Solo para pruebas y datos de demo: normalmente lo fija @PrePersist. */
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public com.pulso.group.TrainingGroup getGroup() { return group; }
    public void setGroup(com.pulso.group.TrainingGroup group) { this.group = group; }
    public Boolean getAttendanceConfirmed() { return attendanceConfirmed; }
    public void setAttendanceConfirmed(Boolean attendanceConfirmed) { this.attendanceConfirmed = attendanceConfirmed; }
}
