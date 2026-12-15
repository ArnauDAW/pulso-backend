package com.pulso.user.dto.admin;

import com.pulso.user.entity.RegistrationSource;
import com.pulso.user.entity.User;
import java.time.LocalDateTime;

public class AdminClientResponse {

    private Long id;
    private String name;
    private String phone;
    private String email;
    private RegistrationSource registrationSource;
    private boolean active;
    private boolean emailVerified;
    private boolean blocked;
    private LocalDateTime blockedAt;
    private boolean nameLocked;
    private long noShowCount;
    private com.pulso.membership.MembershipPlan plan;
    private String planLabel;
    private LocalDateTime createdAt;

    public AdminClientResponse() {
    }

    public static AdminClientResponse fromEntity(User user) {
        AdminClientResponse response = new AdminClientResponse();

        response.setId(user.getId());
        response.setName(user.getName());
        response.setPhone(user.getPhone());
        response.setEmail(user.getEmail());
        response.setRegistrationSource(user.getRegistrationSource());
        response.setActive(user.isActive());
        response.setEmailVerified(user.isEmailVerified());
        response.setBlocked(user.isBlocked());
        response.setBlockedAt(user.getBlockedAt());
        response.setNameLocked(user.isNameLocked());
        response.setCreatedAt(user.getCreatedAt());
        response.setPlan(user.getPlan());
        response.setPlanLabel(user.getPlan() == null ? null : user.getPlan().getLabel());

        return response;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public RegistrationSource getRegistrationSource() {
        return registrationSource;
    }

    public void setRegistrationSource(RegistrationSource registrationSource) {
        this.registrationSource = registrationSource;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isBlocked() {
        return blocked;
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public LocalDateTime getBlockedAt() {
        return blockedAt;
    }

    public void setBlockedAt(LocalDateTime blockedAt) {
        this.blockedAt = blockedAt;
    }

    public boolean isNameLocked() {
        return nameLocked;
    }

    public void setNameLocked(boolean nameLocked) {
        this.nameLocked = nameLocked;
    }

    public long getNoShowCount() {
        return noShowCount;
    }

    public void setNoShowCount(long noShowCount) {
        this.noShowCount = noShowCount;
    }

    public com.pulso.membership.MembershipPlan getPlan() { return plan; }
    public void setPlan(com.pulso.membership.MembershipPlan plan) { this.plan = plan; }
    public String getPlanLabel() { return planLabel; }
    public void setPlanLabel(String planLabel) { this.planLabel = planLabel; }
}
