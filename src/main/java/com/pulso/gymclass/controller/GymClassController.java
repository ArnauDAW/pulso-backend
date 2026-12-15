package com.pulso.gymclass.controller;

import com.pulso.gymclass.dto.GymClassRequest;
import com.pulso.gymclass.dto.GymClassResponse;
import com.pulso.gymclass.service.GymClassManager;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/classes")
public class GymClassController {

    private final GymClassManager serviceManager;

    public GymClassController(
            GymClassManager serviceManager) {
        this.serviceManager = serviceManager;
    }

    @GetMapping
    public List<GymClassResponse> findAllActive() {
        return serviceManager.findAllActive();
    }

    @GetMapping("/admin/all")
    public List<GymClassResponse> findAllForAdmin() {
        return serviceManager.findAllForAdmin();
    }

    @GetMapping("/{id}")
    public GymClassResponse findActiveById(
            @PathVariable Long id) {
        return serviceManager.findActiveById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GymClassResponse create(
            @Valid @RequestBody GymClassRequest request) {
        return serviceManager.create(request);
    }

    @PutMapping("/{id}")
    public GymClassResponse update(
            @PathVariable Long id,
            @Valid @RequestBody GymClassRequest request) {
        return serviceManager.update(id, request);
    }

    @PatchMapping("/{id}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable Long id) {
        serviceManager.deactivate(id);
    }

    @PatchMapping("/{id}/reactivate")
    public GymClassResponse reactivate(@PathVariable Long id) {
        return serviceManager.reactivate(id);
    }
}
