package com.pulso.training;

import com.pulso.user.entity.User;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Lo que hizo el socio con una sugerencia del recomendador (aplicarla o descartarla). */
@Entity
@Table(name = "routine_suggestion_feedback")
public class SuggestionFeedback {

    public enum Action { APPLIED, DISMISSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "suggestion_key", nullable = false, length = 160)
    private String suggestionKey;

    @Column(nullable = false, length = 20)
    private String kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Action action;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getSuggestionKey() { return suggestionKey; }
    public void setSuggestionKey(String suggestionKey) { this.suggestionKey = suggestionKey; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public Action getAction() { return action; }
    public void setAction(Action action) { this.action = action; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
