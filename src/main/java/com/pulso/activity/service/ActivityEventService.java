
package com.pulso.activity.service;

import com.pulso.activity.dto.ActivityEventResponse;
import com.pulso.activity.entity.ActivityEvent;
import com.pulso.activity.repository.ActivityEventRepository;
import com.pulso.booking.entity.Booking;
import com.pulso.user.entity.User;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ActivityEventService {

    private static final int PAGE_SIZE = 100;

    private final ActivityEventRepository activityEventRepository;

    public ActivityEventService(
            ActivityEventRepository activityEventRepository) {
        this.activityEventRepository = activityEventRepository;
    }

    @Transactional
    public ActivityEvent record(
            String eventType,
            String description,
            Booking booking,
            User actor) {

        ActivityEvent event = new ActivityEvent();
        event.setEventType(eventType);
        event.setDescription(description);
        event.setBooking(booking);
        event.setActor(actor);

        if (actor != null) {
            event.setActorName(actor.getName());
        }

        return activityEventRepository.save(event);
    }

    /** De lo más reciente a lo más antiguo, por páginas de {@link #PAGE_SIZE}. */
    @Transactional(readOnly = true)
    public List<ActivityEventResponse> findRecentEvents(int page) {
        return activityEventRepository
                .findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(Math.max(0, page), PAGE_SIZE))
                .stream()
                .map(ActivityEventResponse::fromEntity)
                .toList();
    }
}
