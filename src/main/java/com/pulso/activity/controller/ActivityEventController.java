package com.pulso.activity.controller;

import com.pulso.activity.dto.ActivityEventResponse;
import com.pulso.activity.service.ActivityEventService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.List;

@RestController
@RequestMapping("/api/admin/activity")
public class ActivityEventController {

    private final ActivityEventService activityEventService;

    public ActivityEventController(
            ActivityEventService activityEventService) {
        this.activityEventService = activityEventService;
    }

    @GetMapping
    public List<ActivityEventResponse> getRecentActivity(
            @RequestParam(defaultValue = "0") int page,
            Authentication authentication) {

        boolean isAdmin = authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));

        if (!isAdmin) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Solo el administrador puede consultar la actividad");
        }

        return activityEventService.findRecentEvents(page);
    }

}
