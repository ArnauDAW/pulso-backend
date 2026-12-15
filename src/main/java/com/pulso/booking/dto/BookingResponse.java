package com.pulso.booking.dto;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;

import java.time.LocalDateTime;

/** Reserva tal como la ven la web y el panel. */
public record BookingResponse(
        Long id,
        Long clientId,
        String clientName,
        String clientPhone,
        String clientEmail,
        Long classId,
        String className,
        String category,
        LocalDateTime startTime,
        LocalDateTime endTime,
        BookingStatus status,
        String notes,
        LocalDateTime createdAt,
        String coach,
        String room,
        Integer rating,
        boolean lateCancellation,
        boolean cancelledByGym,
        boolean privateSession,
        Long groupId,
        String groupName,
        Boolean attendanceConfirmed) {

    public static BookingResponse fromEntity(Booking a) {
        return new BookingResponse(
                a.getId(),
                a.getClient().getId(),
                a.getClient().getName(),
                a.getClient().getPhone(),
                a.getClient().getEmail(),
                a.getGymClass().getId(),
                a.getGymClass().getName(),
                a.getGymClass().getCategoryName(),
                a.getStartTime(),
                a.getEndTime(),
                a.getStatus(),
                a.getNotes(),
                a.getCreatedAt(),
                a.getSlot() == null ? a.getCoach() : a.getSlot().getCoach(),
                a.getSlot() == null ? null : a.getSlot().getRoom(),
                a.getRating(),
                a.isLateCancellation(),
                a.isCancelledByGym(),
                a.isPrivateSession(),
                a.getGroup() == null ? null : a.getGroup().getId(),
                a.getGroup() == null ? null : a.getGroup().getName(),
                a.getAttendanceConfirmed());
    }
}
