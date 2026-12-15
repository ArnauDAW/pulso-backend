package com.pulso.user.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    /** Teléfono de contacto (opcional). Se entra con el correo. */
    @Column(length = 20)
    private String phone;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.CLIENT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RegistrationSource registrationSource;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private boolean emailVerified = false;

    // Bloqueado por el administrador: no puede iniciar sesión ni reservar.
    // Nullable para que ddl-auto=update pueda añadir la columna a la tabla existente.
    @Column(name = "blocked")
    private Boolean blocked;

    @Column(name = "blocked_at")
    private LocalDateTime blockedAt;

    // El administrador ha corregido el nombre: el socio ya no puede cambiarlo.
    @Column(name = "name_locked")
    private Boolean nameLocked;

    // Cuenta eliminada por el administrador (los datos personales se borran y las
    // reservas pasadas se conservan, anónimas, para la contabilidad).
    /** Plan del socio (cuota mensual). Nulo en los administradores. */
    @Enumerated(EnumType.STRING)
    @Column(name = "plan", length = 20)
    private com.pulso.membership.MembershipPlan plan;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;


    public User() {
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();

        if (role == null) {
            role = Role.CLIENT;
        }

        if (registrationSource == null) {
            registrationSource = RegistrationSource.WEB;
        }
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public RegistrationSource getRegistrationSource() {
        return registrationSource;
    }

    public void setRegistrationSource(
            RegistrationSource registrationSource) {
        this.registrationSource = registrationSource;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public boolean isBlocked() {
        return Boolean.TRUE.equals(blocked);
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
        this.blockedAt = blocked ? LocalDateTime.now() : null;
    }

    public LocalDateTime getBlockedAt() {
        return blockedAt;
    }

    public boolean isNameLocked() {
        return Boolean.TRUE.equals(nameLocked);
    }

    public void setNameLocked(boolean nameLocked) {
        this.nameLocked = nameLocked;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    public com.pulso.membership.MembershipPlan getPlan() { return plan; }
    public void setPlan(com.pulso.membership.MembershipPlan plan) { this.plan = plan; }
}
