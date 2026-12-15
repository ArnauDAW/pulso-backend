
package com.pulso.activity.dto;

import com.pulso.activity.entity.ActivityEvent;

import java.time.LocalDateTime;

public class ActivityEventResponse {

    private Long id;
    private String eventType;
    private String description;
    private LocalDateTime createdAt;
    private Long bookingId;
    private String actorName;

    public ActivityEventResponse() {
    }

    public static ActivityEventResponse fromEntity(ActivityEvent event) {
        ActivityEventResponse response = new ActivityEventResponse();

        response.setId(event.getId());
        response.setEventType(event.getEventType());
        response.setDescription(event.getDescription());
        response.setCreatedAt(event.getCreatedAt());
        response.setActorName(event.getActorName());

        if (event.getBooking() != null) {
            response.setBookingId(event.getBooking().getId());
        }

        return response;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public String getActorName() {
        return actorName;
    }

    public void setActorName(String actorName) {
        this.actorName = actorName;
    }
}
